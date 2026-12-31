package com.pulsewa.crm;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.pulsewa.crm.data.ApiClient;
import com.pulsewa.crm.data.CrmRepository;
import com.pulsewa.crm.data.Models;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ChatActivity extends AppCompatActivity {
    public static final String EXTRA_CHAT_ID = "chat_id";

    private String chatId;
    private Models.Conversation chat;
    private LinearLayout messagesContainer;
    private ScrollView messagesScroll;
    private EditText etMessage;
    private TextView tvName, tvSub;
    private ImageButton btnStar;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (PulseWaApp.auth().getCurrentUser() == null) {
            startActivity(new android.content.Intent(this, LoginActivity.class));
            finish();
            return;
        }
        setContentView(R.layout.activity_chat);
        com.pulsewa.crm.ui.EdgeToEdgeUtil.applySystemBarPadding(this);

        chatId = getIntent().getStringExtra(EXTRA_CHAT_ID);
        tvName = findViewById(R.id.tvThreadName);
        tvSub = findViewById(R.id.tvThreadSub);
        btnStar = findViewById(R.id.btnStarChat);
        messagesContainer = findViewById(R.id.messagesContainer);
        messagesScroll = findViewById(R.id.messagesScroll);
        etMessage = findViewById(R.id.etComposer);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnSendMessage).setOnClickListener(v -> sendMessage());
        findViewById(R.id.btnOpenWhatsApp).setOnClickListener(v -> openInWhatsApp(etMessage.getText().toString()));
        findViewById(R.id.btnInsertTemplate).setOnClickListener(v -> pickTemplate());
        findViewById(R.id.btnCrmDetails).setOnClickListener(v -> showCrmSheet());
        btnStar.setOnClickListener(v -> toggleStar());

        loadChat();
    }

    private void loadChat() {
        CrmRepository repo = PulseWaApp.repo();
        if (repo.isLiveMode()) {
            executor.execute(() -> {
                try {
                    Models.Conversation detail = ApiClient.fetchConversationDetail(repo.getServerUrl(), "live", chatId);
                    runOnUiThread(() -> {
                        chat = detail;
                        render();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(this, "Sync error: " + e.getMessage(), Toast.LENGTH_SHORT).show());
                }
            });
        } else {
            chat = repo.findChat(chatId);
            if (chat != null) {
                repo.markRead(chatId);
                render();
            } else {
                finish();
            }
        }
    }

    private void render() {
        if (chat == null) return;
        tvName.setText(chat.name);
        tvSub.setText(Models.stageLabel(chat.stage) + " · " + CrmRepository.formatINR(chat.dealValue) + (chat.company.isEmpty() ? "" : " · " + chat.company));
        btnStar.setImageResource(chat.starred ? android.R.drawable.btn_star_big_on : android.R.drawable.btn_star_big_off);

        messagesContainer.removeAllViews();
        int dp8 = dp(8);
        int dp12 = dp(12);
        for (Models.Message m : chat.messages) {
            LinearLayout row = new LinearLayout(this);
            row.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            row.setGravity(m.fromMe ? Gravity.END : Gravity.START);
            row.setPadding(0, dp(4), 0, dp(4));

            LinearLayout bubble = new LinearLayout(this);
            bubble.setOrientation(LinearLayout.VERTICAL);
            bubble.setPadding(dp12, dp8, dp12, dp(6));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            bp.setMargins(m.fromMe ? dp(48) : 0, 0, m.fromMe ? 0 : dp(48), 0);
            bubble.setLayoutParams(bp);

            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(12));
            bg.setColor(m.fromMe ? 0xFFD9FDD3 : 0xFFFFFFFF);
            bubble.setBackground(bg);
            bubble.setElevation(dp(1));

            TextView tvBody = new TextView(this);
            tvBody.setText(m.text);
            tvBody.setTextColor(0xFF111B21);
            tvBody.setTextSize(14f);
            bubble.addView(tvBody);

            TextView tvTime = new TextView(this);
            tvTime.setText(timeFmt.format(new Date(m.timestampMs)) + (m.fromMe ? "  ✓✓" : ""));
            tvTime.setTextColor(0xFF54656F);
            tvTime.setTextSize(10.5f);
            tvTime.setGravity(Gravity.END);
            bubble.addView(tvTime);

            row.addView(bubble);
            messagesContainer.addView(row);
        }
        messagesScroll.post(() -> messagesScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void sendMessage() {
        if (chat == null) return;
        String text = etMessage.getText().toString().trim();
        if (text.isEmpty()) return;
        CrmRepository repo = PulseWaApp.repo();
        etMessage.setText("");

        if (repo.isLiveMode()) {
            executor.execute(() -> {
                try {
                    ApiClient.sendLiveMessage(repo.getServerUrl(), "live", chat.id, text);
                    Models.Conversation updated = ApiClient.fetchConversationDetail(repo.getServerUrl(), "live", chat.id);
                    runOnUiThread(() -> {
                        chat = updated;
                        render();
                        Toast.makeText(this, "Sent via WhatsApp Web", Toast.LENGTH_SHORT).show();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(this, "Send failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
                }
            });
        } else {
            repo.addLocalMessage(chat.id, text, true);
            chat = repo.findChat(chat.id);
            render();
        }
    }

    private void openInWhatsApp(String prefill) {
        if (chat == null) return;
        String url = CrmRepository.buildWaMeUrl(chat.phone != null && !chat.phone.isEmpty() ? chat.phone : chat.id, prefill);
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        try {
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "No app available to open WhatsApp link", Toast.LENGTH_SHORT).show();
        }
    }

    private void pickTemplate() {
        if (chat == null) return;
        List<Models.Template> list = PulseWaApp.repo().getTemplates();
        String[] names = new String[list.size()];
        for (int i = 0; i < list.size(); i++) names[i] = list.get(i).name;
        new AlertDialog.Builder(this)
                .setTitle("Insert Quick Template")
                .setItems(names, (d, which) -> {
                    Models.Template t = list.get(which);
                    String rendered = PulseWaApp.repo().renderTemplate(t.body, chat, PulseWaApp.repo().getDefaultShareLink());
                    etMessage.setText(rendered);
                    etMessage.setSelection(rendered.length());
                    PulseWaApp.repo().incrementTemplateUsage(t.id);
                })
                .show();
    }

    private void toggleStar() {
        if (chat == null) return;
        chat.starred = !chat.starred;
        persistMeta();
        render();
    }

    private void showCrmSheet() {
        if (chat == null) return;
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_crm_details, null);
        Spinner spStage = view.findViewById(R.id.spDetailStage);
        EditText etValue = view.findViewById(R.id.etDetailValue);
        EditText etNote = view.findViewById(R.id.etDetailNote);
        TextView tvNotes = view.findViewById(R.id.tvExistingNotes);

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, Models.STAGE_LABELS);
        spStage.setAdapter(adapter);
        spStage.setSelection(Models.stageIndex(chat.stage));
        etValue.setText(String.valueOf(chat.dealValue));

        StringBuilder nb = new StringBuilder();
        for (Models.Note n : chat.notes) nb.append("• ").append(n.text).append(" (").append(n.author).append(")\n");
        tvNotes.setText(nb.length() == 0 ? "No internal notes yet." : nb.toString().trim());

        new AlertDialog.Builder(this)
                .setTitle("CRM Details · " + chat.name)
                .setView(view)
                .setPositiveButton("Save", (d, w) -> {
                    chat.stage = Models.STAGE_KEYS[spStage.getSelectedItemPosition()];
                    try {
                        chat.dealValue = Long.parseLong(etValue.getText().toString().trim());
                    } catch (NumberFormatException ignored) {}
                    String noteText = etNote.getText().toString().trim();
                    if (!noteText.isEmpty()) {
                        if (PulseWaApp.repo().isLiveMode()) {
                            executor.execute(() -> {
                                try {
                                    ApiClient.addLiveNote(PulseWaApp.repo().getServerUrl(), "live", chat.id, noteText);
                                } catch (Exception ignored) {}
                            });
                        } else {
                            PulseWaApp.repo().addNote(chat.id, noteText);
                        }
                        com.pulsewa.crm.data.AuthManager.Account cur = PulseWaApp.auth().getCurrentUser();
                        String noteAuthor = cur == null ? "Teacher" : (cur.displayName == null || cur.displayName.isEmpty() ? cur.username : cur.displayName);
                        chat.notes.add(0, new Models.Note("n", noteText, noteAuthor, System.currentTimeMillis()));
                    }
                    persistMeta();
                    render();
                    Toast.makeText(this, "CRM details updated", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void persistMeta() {
        CrmRepository repo = PulseWaApp.repo();
        if (repo.isLiveMode()) {
            executor.execute(() -> {
                try {
                    ApiClient.patchConversation(repo.getServerUrl(), "live", chat);
                } catch (Exception ignored) {}
            });
        } else {
            repo.updateConversationMeta(chat.id, chat.stage, chat.dealValue, chat.starred, new ArrayList<>(chat.tags));
        }
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
