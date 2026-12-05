package br.com.widgetbridge.android;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

public final class OpenJackActivity extends Activity {
    private static final String CHATGPT = "com.openai.chatgpt";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            openChat();
        } finally {
            finish();
        }
    }

    private void openChat() {
        if (!BuildConfig.DOT_CHAT_URL.isEmpty()) {
            Intent direct = new Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.DOT_CHAT_URL))
                .addCategory(Intent.CATEGORY_BROWSABLE).setPackage(CHATGPT);
            try {
                startActivity(direct);
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) { }
        }
        Intent launch = getPackageManager().getLaunchIntentForPackage(CHATGPT);
        if (launch != null) {
            try {
                startActivity(launch);
                if (!BuildConfig.DOT_CHAT_URL.isEmpty()) Toast.makeText(this, R.string.regular_chat, Toast.LENGTH_LONG).show();
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) { }
        }
        Toast.makeText(this, R.string.missing_app, Toast.LENGTH_LONG).show();
    }
}
