package com.example.projectcuoikiltdd;

import static org.junit.Assert.*;

import android.content.Intent;
import android.os.SystemClock;
import android.widget.EditText;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.projectcuoikiltdd.activity.ChatActivity;
import com.example.projectcuoikiltdd.viewmodel.ChatViewModel;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Opt-in check of Android -> local backend -> Gemini, without creating trip records. */
@RunWith(AndroidJUnit4.class)
public class LiveAiConnectionTest {
    @Test public void greetingReceivesAnActualReplyOnChatScreen() throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("liveBackend")));
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (ActivityScenario<ChatActivity> screen = ActivityScenario.launch(new Intent(context, ChatActivity.class))) {
            screen.onActivity(activity -> {
                ((EditText) activity.findViewById(R.id.chatInput)).setText("chào");
                activity.findViewById(R.id.chatSend).performClick();
            });
            AtomicBoolean completed = new AtomicBoolean();
            long deadline = SystemClock.elapsedRealtime() + 45000;
            while (!completed.get() && SystemClock.elapsedRealtime() < deadline) {
                screen.onActivity(activity -> {
                    var model = new ViewModelProvider(activity).get(ChatViewModel.class);
                    if (!model.busy) {
                        assertNull("Backend/Gemini error: " + model.error, model.error);
                        assertEquals(2, model.messages.size());
                        assertEquals("assistant", model.messages.get(1).role);
                        assertFalse(model.messages.get(1).content.trim().isEmpty());
                        assertTrue(activity.findViewById(R.id.chatInput).isEnabled());
                        completed.set(true);
                    }
                });
                if (!completed.get()) Thread.sleep(150);
            }
            assertTrue("Chat did not complete within 45 seconds", completed.get());
        }
    }
}
