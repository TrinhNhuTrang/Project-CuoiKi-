package com.example.projectcuoikiltdd.activity;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.data.entity.ChatMessage;
import com.example.projectcuoikiltdd.data.entity.ChatPlace;
import com.example.projectcuoikiltdd.data.entity.TripDraft;
import com.example.projectcuoikiltdd.viewmodel.ChatViewModel;
import com.example.projectcuoikiltdd.viewmodel.ChuyenDiViewModel;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

public class ChatActivity extends LocalizedActivity {
    private ChatViewModel model;
    private ChuyenDiViewModel trips;
    private EditText input;
    private RecyclerView messages;
    private MessagesAdapter adapter;
    private int displayedCount;
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_chat);
        View root = findViewById(R.id.chatRoot);
        WindowCompat.getInsetsController(getWindow(), root).setAppearanceLightStatusBars(true);
        int padding = root.getPaddingLeft();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(padding + insets.left, padding + insets.top,
                    padding + insets.right, padding + insets.bottom);
            return windowInsets;
        });
        model = new ViewModelProvider(this).get(ChatViewModel.class);
        trips = new ViewModelProvider(this).get(ChuyenDiViewModel.class);
        input = findViewById(R.id.chatInput);
        messages = findViewById(R.id.chatMessages);
        messages.setLayoutManager(new LinearLayoutManager(this));
        adapter = new MessagesAdapter();
        messages.setAdapter(adapter);
        findViewById(R.id.chatBack).setOnClickListener(view -> finish());
        findViewById(R.id.chatSend).setOnClickListener(view -> withBackendAccess(() -> {
            if (model.send(input.getText().toString())) input.setText("");
        }));
        findViewById(R.id.chatRetry).setOnClickListener(view -> withBackendAccess(() -> model.retry()));
        findViewById(R.id.chatEdit).setOnClickListener(view -> {
            String failed = model.messages.get(model.messages.size() - 1).content;
            model.discardFailedMessage();
            input.setText(failed);
            input.setSelection(input.length());
            input.requestFocus();
        });
        findViewById(R.id.chatSelection).setOnClickListener(view -> model.clearSelection());
        findViewById(R.id.chatNew).setOnClickListener(view -> {
            model.newConversation();
            input.setText("");
        });
        findViewById(R.id.chatMore).setOnClickListener(this::showMenu);
        findViewById(R.id.chatSuggestItinerary).setOnClickListener(view -> sendSuggestion(R.string.chat_prompt_itinerary));
        findViewById(R.id.chatSuggestDalat).setOnClickListener(view -> sendSuggestion(R.string.chat_prompt_dalat));
        findViewById(R.id.chatSuggestBeach).setOnClickListener(view -> sendSuggestion(R.string.chat_prompt_beach));
        model.changes().observe(this, revision -> render());
        trips.resumeSubmission();
        trips.changes().observe(this, revision -> {
            int id = trips.takeCreatedTrip();
            if (id > 0) startActivity(ChiTietChuyenDiActivity.openSaved(this, id));
            render();
        });
    }

    private void sendSuggestion(int prompt) {
        if (model.busy || model.hasFailedMessage()) return;
        model.clearSelection();
        input.setText(getString(prompt));
        withBackendAccess(() -> {
            if (model.send(input.getText().toString())) input.setText("");
        });
    }

    private void showMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, R.string.chat_new);
        if (model.selectedName != null) {
            menu.getMenu().add(0, 2, 1, R.string.chat_clear_place);
        }
        menu.getMenu().add(0, 3, 2, R.string.chat_close);
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    model.newConversation();
                    input.setText("");
                    break;
                case 2:
                    model.clearSelection();
                    break;
                case 3:
                    finish();
                    break;
            }
            return true;
        });
        menu.show();
    }

    private void render() {
        adapter.notifyDataSetChanged();
        if (displayedCount != adapter.getItemCount()) {
            int last = adapter.getItemCount() - 1;
            if (!model.messages.isEmpty() && model.messages.get(model.messages.size() - 1).draftResponse != null) {
                ((LinearLayoutManager) messages.getLayoutManager()).scrollToPositionWithOffset(last, 0);
            } else messages.scrollToPosition(last);
        }
        displayedCount = adapter.getItemCount();
        findViewById(R.id.chatWaiting).setVisibility(model.busy || trips.busy ? View.VISIBLE : View.GONE);
        boolean canSend = !model.busy && !model.hasFailedMessage();
        findViewById(R.id.chatSend).setEnabled(canSend);
        findViewById(R.id.chatSend).setAlpha(canSend ? 1f : 0.45f);
        findViewById(R.id.chatSuggestItinerary).setEnabled(canSend);
        findViewById(R.id.chatSuggestDalat).setEnabled(canSend);
        findViewById(R.id.chatSuggestBeach).setEnabled(canSend);
        input.setEnabled(canSend);
        TextView error = findViewById(R.id.chatError);
        String message = trips.error != null ? trips.error : model.error;
        error.setText(message);
        error.setVisibility(message == null ? View.GONE : View.VISIBLE);
        findViewById(R.id.chatErrorActions).setVisibility(model.hasFailedMessage() ? View.VISIBLE : View.GONE);
        findViewById(R.id.chatRetry).setVisibility(model.retryable ? View.VISIBLE : View.GONE);
        Button retry = findViewById(R.id.chatRetry);
        retry.setEnabled(!model.busy && model.retryDelayMillis() == 0);
        retry.setText(model.retryDelayMillis() > 0 ? R.string.chat_retry_wait : R.string.chat_retry);
        Button selection = findViewById(R.id.chatSelection);
        selection.setVisibility(model.selectedName == null ? View.GONE : View.VISIBLE);
        selection.setEnabled(canSend);
        selection.setText(getString(R.string.chat_selected, model.selectedName));
        ChatPlace detail = model.consumeDetail();
        if (detail != null) {
            Intent intent = new Intent(this, DetailActivity.class);
            if (detail.local) intent.putExtra(DetailActivity.EXTRA_PLACE_ID, detail.id);
            intent.putExtra(DetailActivity.EXTRA_PLACE_NAME, detail.name);
            intent.putExtra(DetailActivity.EXTRA_PLACE_ADDRESS, detail.address);
            intent.putExtra(DetailActivity.EXTRA_PLACE_DESCRIPTION, detail.description);
            if (detail.ticketPrice != null) intent.putExtra(DetailActivity.EXTRA_PLACE_PRICE, detail.ticketPrice.doubleValue());
            if (detail.latitude != null && detail.longitude != null) {
                intent.putExtra(DetailActivity.EXTRA_PLACE_LATITUDE, detail.latitude.doubleValue());
                intent.putExtra(DetailActivity.EXTRA_PLACE_LONGITUDE, detail.longitude.doubleValue());
            }
            startActivity(intent);
        }
    }

    private class MessagesAdapter extends RecyclerView.Adapter<MessageHolder> {
        @NonNull
        @Override
        public MessageHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new MessageHolder(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_chat_message, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull MessageHolder holder, int position) {
            boolean welcome = position == 0;
            ChatMessage message = welcome
                    ? new ChatMessage("assistant", getString(R.string.chat_welcome), Collections.emptyList())
                    : model.messages.get(position - 1);
            boolean user = "user".equals(message.role);
            holder.avatar.setVisibility(user ? View.GONE : View.VISIBLE);
            holder.userAvatar.setVisibility(user ? View.VISIBLE : View.GONE);
            holder.column.setGravity(user ? Gravity.END : Gravity.START);
            holder.metadata.setGravity((user ? Gravity.END : Gravity.START) | Gravity.CENTER_VERTICAL);
            holder.role.setText(user ? R.string.chat_user : R.string.chat_assistant);
            holder.role.setTextColor(ContextCompat.getColor(ChatActivity.this,
                    user ? R.color.text_title : R.color.home_action));
            holder.time.setText(timeFormat.format(new Date(welcome ? model.startedAt : message.sentAt)));
            holder.content.setText(message.content);
            holder.content.setBackgroundResource(user ? R.drawable.bg_chat_user : R.drawable.bg_chat_assistant);
            holder.content.setTextColor(ContextCompat.getColor(ChatActivity.this,
                    user ? R.color.white : R.color.text_title));
            holder.places.removeAllViews();
            if (message.tripSetup != null && message.draftResponse == null) {
                com.google.android.material.button.MaterialButton create = new com.google.android.material.button.MaterialButton(ChatActivity.this);
                create.setText(R.string.plan_create);
                create.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                        ContextCompat.getColor(ChatActivity.this, R.color.green_primary)));
                create.setEnabled(!model.busy && !model.hasFailedMessage() && trips.canSubmit());
                create.setOnClickListener(view -> startActivity(new Intent(ChatActivity.this, TaoChuyenDiActivity.class)
                        .putExtra(TaoChuyenDiActivity.EXTRA_CHAT_SETUP, message.tripSetup)));
                holder.places.addView(create);
            }
            if (message.draftResponse != null) {
                showItinerary(holder, message);
                return;
            }
            for (ChatPlace place : message.places) {
                View card = LayoutInflater.from(ChatActivity.this)
                        .inflate(R.layout.item_chat_place, holder.places, false);
                ((TextView) card.findViewById(R.id.chatPlaceName)).setText(place.name);
                ((TextView) card.findViewById(R.id.chatPlaceAddress)).setText(place.address);
                ((TextView) card.findViewById(R.id.chatPlaceDescription)).setText(place.description);
                String price = getString(R.string.chat_price_unknown);
                if (place.ticketPrice != null) {
                    price = place.ticketPrice == 0 ? getString(R.string.chat_price_free)
                            : getString(R.string.chat_price, NumberFormat.getNumberInstance(
                                    Locale.forLanguageTag("vi-VN")).format(place.ticketPrice));
                }
                ((TextView) card.findViewById(R.id.chatPlacePrice)).setText(price);
                card.setEnabled(!model.busy && !model.hasFailedMessage());
                card.setOnClickListener(view -> model.openPlace(place));
                holder.places.addView(card);
            }
        }

        @Override
        public int getItemCount() {
            return model.messages.size() + 1;
        }
    }

    private void showItinerary(MessageHolder holder, ChatMessage message) {
        try {
            org.json.JSONObject response = new org.json.JSONObject(message.draftResponse);
            org.json.JSONObject plan = response.getJSONObject("itinerary");
            org.json.JSONArray days = plan.getJSONArray("days");
            boolean undated = plan.isNull("startDate") && plan.isNull("endDate");
            for (int index = 0; index < days.length(); index++) {
                org.json.JSONObject day = days.getJSONObject(index);
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                int padding = Math.round(12 * getResources().getDisplayMetrics().density);
                card.setPadding(padding, padding, padding, padding);
                card.setBackgroundResource(R.drawable.bg_chat_place);
                LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
                layout.topMargin = padding;
                holder.places.addView(card, layout);
                TextView heading = itineraryText(undated ? getString(R.string.plan_relative_day, index + 1)
                        : getString(R.string.plan_day, index + 1, day.getString("date")), 17);
                heading.setTypeface(null, android.graphics.Typeface.BOLD);
                card.addView(heading);
                org.json.JSONArray stops = day.getJSONArray("stops");
                for (int stopIndex = 0; stopIndex < stops.length(); stopIndex++) {
                    org.json.JSONObject stop = stops.getJSONObject(stopIndex);
                    int id = stop.getInt("placeId");
                    ChatPlace selected = null;
                    for (ChatPlace place : message.places) if (place.id == id) selected = place;
                    if (selected == null) throw new org.json.JSONException("Unknown itinerary place");
                    ChatPlace place = selected;
                    int period = TripDraft.periodIndex(stop.getString("period"));
                    if (period < 0) throw new org.json.JSONException("Unknown itinerary period");
                    TextView title = itineraryText(getResources().getStringArray(R.array.plan_periods)[period] + " · " + place.name, 15);
                    title.setTypeface(null, android.graphics.Typeface.BOLD);
                    title.setEnabled(!model.busy && !model.hasFailedMessage());
                    title.setOnClickListener(view -> model.openPlace(place));
                    card.addView(title);
                    card.addView(itineraryText(place.address, 12));
                    card.addView(itineraryText(stop.getString("note"), 14));
                }
            }
            holder.places.addView(itineraryText(getString(R.string.plan_facts), 12));
            com.google.android.material.button.MaterialButton create = new com.google.android.material.button.MaterialButton(this);
            create.setText(R.string.plan_create);
            create.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this, R.color.green_primary)));
            create.setEnabled(!model.busy && !model.hasFailedMessage() && trips.canSubmit());
            if (undated) {
                String setup = new org.json.JSONObject().put("destination", plan.getString("destination"))
                        .put("durationDays", days.length()).put("proposalResponse", message.draftResponse).toString();
                create.setOnClickListener(view -> startActivity(new Intent(this, TaoChuyenDiActivity.class)
                        .putExtra(TaoChuyenDiActivity.EXTRA_CHAT_SETUP, setup)));
            } else {
                create.setOnClickListener(view -> {
                    try {
                        TripDraft itinerary = TripDraft.fromChat(message.draftResponse);
                        itinerary.token = message.itineraryToken;
                        trips.submit(itinerary, true, false);
                    } catch (org.json.JSONException | IllegalArgumentException invalid) {
                        android.widget.Toast.makeText(this, R.string.plan_invalid, android.widget.Toast.LENGTH_LONG).show();
                    }
                });
            }
            holder.places.addView(create);
        } catch (org.json.JSONException invalid) {
            holder.places.removeAllViews();
            holder.places.addView(itineraryText(getString(R.string.plan_invalid), 14));
        }
    }

    private TextView itineraryText(String value, int size) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(ContextCompat.getColor(this, R.color.text_title));
        int spacing = Math.round(5 * getResources().getDisplayMetrics().density);
        text.setPadding(0, spacing, 0, spacing);
        return text;
    }

    private static class MessageHolder extends RecyclerView.ViewHolder {
        final TextView role;
        final TextView content;
        final LinearLayout places;
        final View avatar;
        final View userAvatar;
        final TextView time;
        final LinearLayout column;
        final LinearLayout metadata;

        MessageHolder(View item) {
            super(item);
            role = item.findViewById(R.id.messageRole);
            content = item.findViewById(R.id.messageContent);
            places = item.findViewById(R.id.messagePlaces);
            avatar = item.findViewById(R.id.messageAvatar);
            userAvatar = item.findViewById(R.id.messageUserAvatar);
            time = item.findViewById(R.id.messageTime);
            column = item.findViewById(R.id.messageColumn);
            metadata = item.findViewById(R.id.messageMetadata);
        }
    }
}
