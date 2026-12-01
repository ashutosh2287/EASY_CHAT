package com.chatterbox.easychat;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;

import com.chatterbox.easychat.utils.LegalDocuments;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hbb20.CountryCodePicker;

public class LoginPhoneNumberActivity extends BaseActivity {

    CountryCodePicker countryCodePicker;
    TextInputEditText phoneInput;
    TextInputLayout phoneInputLayout;
    Button sendOtpBtn;
    ProgressBar progressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login_phone_number);

        countryCodePicker = findViewById(R.id.login_countrycode);
        phoneInput = findViewById(R.id.login_mobile_number);
        phoneInputLayout = findViewById(R.id.phone_input_layout);
        sendOtpBtn = findViewById(R.id.send_otp_btn);
        progressBar = findViewById(R.id.login_progress_bar);

        findViewById(R.id.privacy_policy_btn).setOnClickListener(
                v -> openLegalDocument(LegalDocuments.PRIVACY));
        findViewById(R.id.terms_of_service_btn).setOnClickListener(
                v -> openLegalDocument(LegalDocuments.TERMS));

        progressBar.setVisibility(View.GONE);

        countryCodePicker.registerCarrierNumberEditText(phoneInput);
        sendOtpBtn.setOnClickListener((v) -> {
            if (!countryCodePicker.isValidFullNumber()) {
                phoneInputLayout.setError(getString(R.string.invalid_phone_number));
                return;
            }
            phoneInputLayout.setError(null);
            setLoading(true);
            Intent intent = new Intent(LoginPhoneNumberActivity.this, LoginOtpActivity.class);
            intent.putExtra("phone", countryCodePicker.getFullNumberWithPlus());
            startActivity(intent);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        });
    }

    private void openLegalDocument(String document) {
        Intent intent = new Intent(this, LegalDocumentActivity.class);
        intent.putExtra(LegalDocuments.EXTRA_DOCUMENT, document);
        startActivity(intent);
    }

    private void setLoading(boolean loading) {
        if (loading) {
            sendOtpBtn.setVisibility(View.GONE);
            progressBar.setVisibility(View.VISIBLE);
        } else {
            sendOtpBtn.setVisibility(View.VISIBLE);
            progressBar.setVisibility(View.GONE);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        setLoading(false);
    }
}