package com.satyam.qrapp.ui;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.provider.ContactsContract;
import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

import com.satyam.qrapp.QrResultParser;
import com.satyam.qrapp.QrSafetyInspector;
import com.satyam.qrapp.R;
import com.satyam.qrapp.databinding.BottomSheetScanResultBinding;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

/**
 * Shared helper that renders the smart QR result bottom sheet with the
 * On-Device Safety & Phishing Inspector report.
 */
public final class QrResultSheetHelper {

    private QrResultSheetHelper() {
    }

    @NonNull
    public static BottomSheetDialog showResultSheet(
            @NonNull Context context,
            @NonNull View feedbackAnchor,
            @NonNull String rawValue,
            @NonNull String dismissButtonLabel,
            @Nullable Runnable onDismiss
    ) {
        QrResultParser.ParsedResult parsed = QrResultParser.parse(rawValue);
        QrSafetyInspector.SafetyReport safety = QrSafetyInspector.inspect(parsed);

        BottomSheetDialog dialog = new BottomSheetDialog(context);
        BottomSheetScanResultBinding sheet = BottomSheetScanResultBinding.inflate(
                LayoutInflater.from(context)
        );
        dialog.setContentView(sheet.getRoot());

        bindSafetyReport(context, sheet, safety);
        sheet.tvResultContent.setText(parsed.displayValue);
        sheet.btnScanAgain.setText(dismissButtonLabel);

        switch (parsed.type) {
            case URL:
                sheet.chipResultType.setText(R.string.result_type_url);
                sheet.btnPrimaryAction.setVisibility(View.VISIBLE);
                if (safety.level == QrSafetyInspector.RiskLevel.HIGH_RISK) {
                    sheet.btnPrimaryAction.setText(R.string.action_open_anyway);
                    sheet.btnPrimaryAction.setBackgroundTintList(
                            ColorStateList.valueOf(ContextCompat.getColor(context, R.color.safety_risk_fg))
                    );
                    sheet.btnPrimaryAction.setIconResource(R.drawable.ic_warning);
                    sheet.btnPrimaryAction.setOnClickListener(v ->
                            confirmAndOpenHighRiskUrl(context, feedbackAnchor, parsed.actionUri, safety));
                } else {
                    sheet.btnPrimaryAction.setText(R.string.action_open_link);
                    sheet.btnPrimaryAction.setIconResource(R.drawable.ic_open_in_new);
                    sheet.btnPrimaryAction.setOnClickListener(v -> {
                        if (!QrResultParser.isSafeWebUrl(parsed.actionUri)) {
                            showSnackbar(feedbackAnchor, context.getString(R.string.error_unsafe_url));
                            return;
                        }
                        launchUri(context, feedbackAnchor, parsed.actionUri);
                    });
                }
                break;
            case UPI:
                sheet.chipResultType.setText(R.string.result_type_upi);
                if (parsed.actionUri != null) {
                    sheet.btnPrimaryAction.setVisibility(View.VISIBLE);
                    sheet.btnPrimaryAction.setText(R.string.action_pay_upi);
                    sheet.btnPrimaryAction.setIconResource(R.drawable.ic_open_in_new);
                    sheet.btnPrimaryAction.setOnClickListener(v ->
                            launchUri(context, feedbackAnchor, parsed.actionUri));
                } else {
                    sheet.btnPrimaryAction.setVisibility(View.GONE);
                }
                break;
            case VCARD:
                sheet.chipResultType.setText(R.string.result_type_vcard);
                sheet.btnPrimaryAction.setVisibility(View.VISIBLE);
                sheet.btnPrimaryAction.setText(R.string.action_save_contact);
                sheet.btnPrimaryAction.setIconResource(R.drawable.ic_person);
                sheet.btnPrimaryAction.setOnClickListener(v ->
                        openInsertContact(context, feedbackAnchor, parsed.rawValue));
                break;
            case EMAIL:
                sheet.chipResultType.setText(R.string.result_type_email);
                sheet.btnPrimaryAction.setVisibility(View.VISIBLE);
                sheet.btnPrimaryAction.setText(R.string.action_send_email);
                sheet.btnPrimaryAction.setIconResource(R.drawable.ic_email);
                sheet.btnPrimaryAction.setOnClickListener(v ->
                        launchUri(context, feedbackAnchor, parsed.actionUri));
                break;
            case PHONE:
                sheet.chipResultType.setText(R.string.result_type_phone);
                sheet.btnPrimaryAction.setVisibility(View.VISIBLE);
                sheet.btnPrimaryAction.setText(R.string.action_call);
                sheet.btnPrimaryAction.setIconResource(R.drawable.ic_phone);
                sheet.btnPrimaryAction.setOnClickListener(v ->
                        launchUri(context, feedbackAnchor, parsed.actionUri));
                break;
            case SMS:
                sheet.chipResultType.setText(R.string.result_type_sms);
                sheet.btnPrimaryAction.setVisibility(View.VISIBLE);
                sheet.btnPrimaryAction.setText(R.string.action_send_sms);
                sheet.btnPrimaryAction.setIconResource(R.drawable.ic_sms);
                sheet.btnPrimaryAction.setOnClickListener(v ->
                        launchUri(context, feedbackAnchor, parsed.actionUri));
                break;
            case WIFI:
                sheet.chipResultType.setText(R.string.result_type_wifi);
                sheet.btnPrimaryAction.setVisibility(View.VISIBLE);
                sheet.btnPrimaryAction.setText(R.string.action_copy_wifi_password);
                sheet.btnPrimaryAction.setIconResource(R.drawable.ic_copy);
                String wifiCopy = parsed.secondaryCopyValue != null
                        ? parsed.secondaryCopyValue
                        : parsed.rawValue;
                sheet.btnPrimaryAction.setOnClickListener(v ->
                        copyText(context, feedbackAnchor, wifiCopy));
                break;
            case TEXT:
            default:
                sheet.chipResultType.setText(R.string.result_type_text);
                sheet.btnPrimaryAction.setVisibility(View.GONE);
                break;
        }

        sheet.btnCopy.setOnClickListener(v -> copyText(context, feedbackAnchor, parsed.rawValue));
        sheet.btnShare.setOnClickListener(v -> shareText(context, parsed.rawValue));
        sheet.btnScanAgain.setOnClickListener(v -> dialog.dismiss());

        dialog.setOnDismissListener(d -> {
            if (onDismiss != null) {
                onDismiss.run();
            }
        });

        dialog.show();
        return dialog;
    }

    private static void bindSafetyReport(
            @NonNull Context context,
            @NonNull BottomSheetScanResultBinding sheet,
            @NonNull QrSafetyInspector.SafetyReport safety
    ) {
        int bgColorRes;
        int fgColorRes;
        int iconRes;

        switch (safety.level) {
            case HIGH_RISK:
                bgColorRes = R.color.safety_risk_bg;
                fgColorRes = R.color.safety_risk_fg;
                iconRes = R.drawable.ic_warning;
                break;
            case CAUTION:
                bgColorRes = R.color.safety_caution_bg;
                fgColorRes = R.color.safety_caution_fg;
                iconRes = R.drawable.ic_warning;
                break;
            case SAFE:
            default:
                bgColorRes = R.color.safety_safe_bg;
                fgColorRes = R.color.safety_safe_fg;
                iconRes = R.drawable.ic_shield;
                break;
        }

        int bgColor = ContextCompat.getColor(context, bgColorRes);
        int fgColor = ContextCompat.getColor(context, fgColorRes);

        sheet.cardSafety.setCardBackgroundColor(bgColor);
        sheet.ivSafetyIcon.setImageResource(iconRes);
        ImageViewCompat.setImageTintList(sheet.ivSafetyIcon, ColorStateList.valueOf(fgColor));
        sheet.tvSafetyHeadline.setText(safety.headline);
        sheet.tvSafetyHeadline.setTextColor(fgColor);
        sheet.tvSafetyReasons.setText(formatReasons(safety));
        sheet.tvSafetyReasons.setTextColor(fgColor);
        sheet.tvSafetyFooter.setTextColor(fgColor);
    }

    @NonNull
    private static String formatReasons(@NonNull QrSafetyInspector.SafetyReport safety) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < safety.reasons.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append("• ").append(safety.reasons.get(i));
        }
        return sb.toString();
    }

    private static void confirmAndOpenHighRiskUrl(
            @NonNull Context context,
            @NonNull View feedbackAnchor,
            @Nullable String url,
            @NonNull QrSafetyInspector.SafetyReport safety
    ) {
        if (!QrResultParser.isSafeWebUrl(url)) {
            showSnackbar(feedbackAnchor, context.getString(R.string.error_unsafe_url));
            return;
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.risk_confirm_title)
                .setMessage(context.getString(R.string.risk_confirm_message, formatReasons(safety)))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_open_anyway, (d, which) ->
                        launchUri(context, feedbackAnchor, url))
                .show();
    }

    private static void openInsertContact(
            @NonNull Context context,
            @NonNull View feedbackAnchor,
            @NonNull String vcard
    ) {
        String name = QrResultParser.extractVCardField(vcard, "FN");
        String org = QrResultParser.extractVCardField(vcard, "ORG");
        String phone = QrResultParser.extractVCardField(vcard, "TEL");
        String email = QrResultParser.extractVCardField(vcard, "EMAIL");
        String url = QrResultParser.extractVCardField(vcard, "URL");

        Intent intent = new Intent(ContactsContract.Intents.Insert.ACTION);
        intent.setType(ContactsContract.RawContacts.CONTENT_TYPE);
        if (!name.isEmpty()) {
            intent.putExtra(ContactsContract.Intents.Insert.NAME, name);
        }
        if (!org.isEmpty()) {
            intent.putExtra(ContactsContract.Intents.Insert.COMPANY, org);
        }
        if (!phone.isEmpty()) {
            intent.putExtra(ContactsContract.Intents.Insert.PHONE, phone);
        }
        if (!email.isEmpty()) {
            intent.putExtra(ContactsContract.Intents.Insert.EMAIL, email);
        }
        if (!url.isEmpty()) {
            intent.putExtra(ContactsContract.Intents.Insert.NOTES, url);
        }
        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            showSnackbar(feedbackAnchor, context.getString(R.string.error_open_content));
        }
    }

    private static void launchUri(
            @NonNull Context context,
            @NonNull View feedbackAnchor,
            @Nullable String uriString
    ) {
        if (uriString == null || uriString.isEmpty()) {
            showSnackbar(feedbackAnchor, context.getString(R.string.error_open_content));
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(uriString));
            context.startActivity(intent);
        } catch (ActivityNotFoundException | IllegalArgumentException e) {
            showSnackbar(feedbackAnchor, context.getString(R.string.error_open_content));
        }
    }

    private static void copyText(
            @NonNull Context context,
            @NonNull View feedbackAnchor,
            @NonNull String text
    ) {
        ClipboardManager clipboard =
                (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.app_name), text));
            showSnackbar(feedbackAnchor, context.getString(R.string.copied_to_clipboard));
        }
    }

    private static void shareText(@NonNull Context context, @NonNull String text) {
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_TEXT, text);
        context.startActivity(Intent.createChooser(
                shareIntent,
                context.getString(R.string.share_result_title)
        ));
    }

    private static void showSnackbar(@NonNull View anchor, @NonNull String message) {
        Snackbar.make(anchor, message, Snackbar.LENGTH_SHORT).show();
    }
}
