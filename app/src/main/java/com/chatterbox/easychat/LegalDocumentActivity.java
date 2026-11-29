package com.chatterbox.easychat;

import android.os.Bundle;
import android.widget.TextView;

import com.chatterbox.easychat.utils.LegalDocuments;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Displays bundled privacy/terms text; no network access or WebView needed. */
public class LegalDocumentActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_legal_document);

        String document = getIntent() != null
                ? getIntent().getStringExtra(LegalDocuments.EXTRA_DOCUMENT) : null;
        TextView title = findViewById(R.id.legal_title);
        TextView body = findViewById(R.id.legal_body);
        title.setText(LegalDocuments.title(document));
        body.setText(readAsset(LegalDocuments.asset(document)));
    }

    private String readAsset(String asset) {
        try (InputStream stream = getAssets().open(asset);
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            StringBuilder text = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                text.append(line).append('\n');
            }
            return text.toString();
        } catch (Exception e) {
            return getString(R.string.legal_document_unavailable);
        }
    }
}
