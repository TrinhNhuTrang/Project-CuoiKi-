package com.example.projectcuoikiltdd.viewmodel;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.AndroidViewModel;

import com.example.projectcuoikiltdd.data.entity.ChatMessage;
import com.example.projectcuoikiltdd.data.entity.ChatPlace;
import com.example.projectcuoikiltdd.data.repository.ChatRepository;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ChatViewModel extends AndroidViewModel {
    public long startedAt = System.currentTimeMillis();
    public final List<ChatMessage> messages = new ArrayList<>();
    private final MutableLiveData<Integer> changes = new MutableLiveData<>(0);
    private final ChatRepository repository;
    public ChatViewModel(android.app.Application application) {
        super(application);
        repository = new ChatRepository(application);
    }
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final Handler main = new Handler(Looper.getMainLooper());
    private JSONObject failedRequest;
    private Integer selectedId;
    private ChatPlace detailToOpen;
    private int generation;
    private int revision;
    private long retryAt;
    public boolean busy;
    public boolean retryable;
    public String error;
    public String selectedName;

    public LiveData<Integer> changes() {
        return changes;
    }

    public boolean send(String rawText) {
        String text = rawText.trim();
        if (busy || failedRequest != null || text.isEmpty()) {
            return false;
        }
        if (text.codePointCount(0, text.length()) > 2000) {
            error = "Tin nhắn tối đa 2000 ký tự.";
            notifyChanged();
            return false;
        }
        try {
            JSONObject request = repository.request(text, messages, selectedId);
            messages.add(new ChatMessage("user", text, Collections.emptyList()));
            submit(request);
            return true;
        } catch (JSONException exception) {
            error = "Chưa thể tạo tin nhắn. Hãy thử lại.";
            notifyChanged();
            return false;
        }
    }

    public boolean hasFailedMessage() {
        return failedRequest != null;
    }

    public void retry() {
        if (!busy && retryable && failedRequest != null && retryDelayMillis() == 0) {
            submit(failedRequest);
        }
    }

    public long retryDelayMillis() {
        return Math.max(0, retryAt - SystemClock.elapsedRealtime());
    }

    public void discardFailedMessage() {
        if (busy || failedRequest == null) {
            return;
        }
        messages.remove(messages.size() - 1);
        failedRequest = null;
        error = null;
        notifyChanged();
    }

    private void submit(JSONObject request) {
        retryAt = 0;
        busy = true;
        error = null;
        failedRequest = null;
        retryable = false;
        int current = generation;
        notifyChanged();
        executor.execute(() -> {
            try {
                ChatMessage reply = repository.send(request);
                main.post(() -> {
                    if (current != generation) return;
                    messages.add(reply);
                    busy = false;
                    notifyChanged();
                });
            } catch (IOException | JSONException exception) {
                main.post(() -> {
                    if (current != generation) return;
                    busy = false;
                    failedRequest = request;
                    setError(exception);
                    notifyChanged();
                });
            }
        });
    }

    public void openPlace(ChatPlace place) {
        if (busy || failedRequest != null) return;
        busy = true;
        error = null;
        retryable = false;
        int current = generation;
        notifyChanged();
        executor.execute(() -> {
            try {
                ChatPlace detail = repository.detail(place);
                main.post(() -> {
                    if (current != generation) return;
                    selectedId = detail.id;
                    selectedName = detail.name;
                    detailToOpen = detail;
                    busy = false;
                    notifyChanged();
                });
            } catch (IOException | JSONException exception) {
                main.post(() -> {
                    if (current != generation) return;
                    busy = false;
                    setError(exception);
                    notifyChanged();
                });
            }
        });
    }

    private void setError(Exception exception) {
        retryAt = 0;
        if (exception instanceof ChatRepository.ApiException) {
            ChatRepository.ApiException apiError = (ChatRepository.ApiException) exception;
            error = apiError.getMessage();
            retryable = apiError.retryable;
            if (apiError.retryAfterSeconds > 0) {
                retryAt = SystemClock.elapsedRealtime() + apiError.retryAfterSeconds * 1000L;
                long deadline = retryAt;
                int current = generation;
                main.postDelayed(() -> {
                    if (current == generation && retryAt == deadline && failedRequest != null) {
                        notifyChanged();
                    }
                }, apiError.retryAfterSeconds * 1000L);
            }
        } else if (exception instanceof JSONException) {
            error = "Phản hồi chưa hợp lệ. Vui lòng thử lại.";
            retryable = true;
        } else {
            error = "Chưa kết nối được dịch vụ. Kiểm tra mạng và thử lại.";
            retryable = true;
        }
    }

    public ChatPlace consumeDetail() {
        ChatPlace detail = detailToOpen;
        detailToOpen = null;
        return detail;
    }

    public void clearSelection() {
        selectedId = null;
        selectedName = null;
        notifyChanged();
    }

    public void newConversation() {
        retryAt = 0;
        startedAt = System.currentTimeMillis();
        generation++;
        messages.clear();
        busy = false;
        failedRequest = null;
        error = null;
        retryable = false;
        detailToOpen = null;
        selectedId = null;
        selectedName = null;
        notifyChanged();
    }

    private void notifyChanged() {
        changes.setValue(++revision);
    }

    @Override
    protected void onCleared() {
        generation++;
        main.removeCallbacksAndMessages(null);
        executor.shutdownNow();
    }
}
