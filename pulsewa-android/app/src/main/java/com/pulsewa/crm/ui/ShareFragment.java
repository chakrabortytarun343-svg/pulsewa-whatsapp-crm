package com.pulsewa.crm.ui;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.pulsewa.crm.PulseWaApp;
import com.pulsewa.crm.R;
import com.pulsewa.crm.data.ApiClient;
import com.pulsewa.crm.data.CrmRepository;
import com.pulsewa.crm.data.Models;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ShareFragment extends Fragment {
    private Spinner spTemplate;
    private EditText etLink, etBody, etTestAr;
    private TextView tvPreview;
    private LinearLayout linksList, autoRepliesList;
    private MaterialSwitch swArMaster;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private static final String[] MATCH_TYPES = {"contains", "exact", "starts_with", "any"};
    private static final String[] MATCH_LABELS = {"Contains keyword(s)", "Matches exactly", "Starts with", "Any incoming message"};

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_share, container, false);
        spTemplate = v.findViewById(R.id.spShareTemplate);
        etLink = v.findViewById(R.id.etShareLink);
        etBody = v.findViewById(R.id.etShareBody);
        tvPreview = v.findViewById(R.id.tvSharePreview);
        linksList = v.findViewById(R.id.shareLinksList);
        autoRepliesList = v.findViewById(R.id.autoRepliesList);
        swArMaster = v.findViewById(R.id.swArMaster);
        etTestAr = v.findViewById(R.id.etTestArInput);

        etLink.setText(PulseWaApp.repo().getDefaultShareLink());
        swArMaster.setChecked(PulseWaApp.repo().isAutoReplyEnabled());
        swArMaster.setOnCheckedChangeListener((btn, checked) -> {
            if (!btn.isPressed()) return;
            PulseWaApp.repo().setAutoReplyEnabled(checked);
            if (PulseWaApp.repo().isLiveMode()) {
                executor.execute(() -> {
                    try {
                        ApiClient.setAutoReplyEnabled(PulseWaApp.repo().getServerUrl(), checked);
                    } catch (Exception ignored) {}
                });
            }
            Toast.makeText(getContext(), checked ? "Auto-replies ON" : "Auto-replies paused", Toast.LENGTH_SHORT).show();
        });

        com.pulsewa.crm.data.AuthManager.Account curUser = PulseWaApp.auth().getCurrentUser();
        boolean canAr = curUser == null || "dev".equals(curUser.role) || "admin".equals(curUser.role) || curUser.canAutoReply;
        boolean canBr = curUser == null || "dev".equals(curUser.role) || "admin".equals(curUser.role) || curUser.canBroadcast;

        View btnAddAr = v.findViewById(R.id.btnAddAutoReply);
        btnAddAr.setEnabled(canAr);
        btnAddAr.setAlpha(canAr ? 1f : 0.45f);
        swArMaster.setEnabled(canAr);
        btnAddAr.setOnClickListener(x -> showAddAutoReplyDialog());
        v.findViewById(R.id.btnTestAr).setOnClickListener(x -> testAutoReply());

        loadTemplates();
        renderAutoReplies();

        if (PulseWaApp.repo().isLiveMode()) {
            syncAutoRepliesFromServer();
        }

        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                renderLinks();
            }
            @Override public void afterTextChanged(Editable s) {}
        };
        etLink.addTextChangedListener(watcher);
        etBody.addTextChangedListener(watcher);

        View btnSysShare = v.findViewById(R.id.btnSystemShare);
        btnSysShare.setEnabled(canBr);
        btnSysShare.setAlpha(canBr ? 1f : 0.45f);
        btnSysShare.setOnClickListener(x -> shareViaAndroidSheet());
        v.findViewById(R.id.btnAddTemplate).setOnClickListener(x -> showAddTemplateDialog());

        return v;
    }

    private void syncAutoRepliesFromServer() {
        String url = PulseWaApp.repo().getServerUrl();
        executor.execute(() -> {
            try {
                ApiClient.AutoReplyPayload payload = ApiClient.fetchAutoReplies(url);
                PulseWaApp.repo().replaceAutoReplies(payload.items, payload.enabled);
                if (getActivity() != null) {
                    getActivity().runOnUiThread(() -> {
                        swArMaster.setChecked(payload.enabled);
                        renderAutoReplies();
                    });
                }
            } catch (Exception ignored) {}
        });
    }

    private String matchLabel(String type) {
        for (int i = 0; i < MATCH_TYPES.length; i++) {
            if (MATCH_TYPES[i].equals(type)) return MATCH_LABELS[i];
        }
        return "Contains";
    }

    private void renderAutoReplies() {
        autoRepliesList.removeAllViews();
        List<Models.AutoReplyRule> rules = PulseWaApp.repo().getAutoReplies();
        if (rules.isEmpty()) {
            TextView empty = new TextView(getContext());
            empty.setText("No auto-replies yet. Tap + Add to create your first custom reply.");
            empty.setTextColor(requireContext().getColor(R.color.muted));
            empty.setTextSize(12.5f);
            empty.setPadding(4, 8, 4, 8);
            autoRepliesList.addView(empty);
            return;
        }

        for (Models.AutoReplyRule r : rules) {
            View row = LayoutInflater.from(getContext()).inflate(R.layout.item_auto_reply, autoRepliesList, false);
            TextView tvName = row.findViewById(R.id.tvArName);
            TextView tvTrigger = row.findViewById(R.id.tvArTrigger);
            TextView tvBody = row.findViewById(R.id.tvArReplyBody);
            TextView tvMeta = row.findViewById(R.id.tvArMeta);
            MaterialSwitch sw = row.findViewById(R.id.swArEnabled);

            tvName.setText(r.name);
            tvTrigger.setText("any".equals(r.matchType) ? "Any incoming message" : (matchLabel(r.matchType) + ": " + r.keyword));
            tvBody.setText(r.reply);
            tvMeta.setText(r.hitCount + " sent · " + r.cooldownMin + "m cooldown" + (r.skipGroups ? " · Skips groups" : ""));

            sw.setChecked(r.enabled);
            sw.setOnCheckedChangeListener((btn, checked) -> {
                if (!btn.isPressed()) return;
                PulseWaApp.repo().toggleAutoReply(r.id, checked);
                if (PulseWaApp.repo().isLiveMode()) {
                    executor.execute(() -> {
                        try {
                            ApiClient.toggleAutoReply(PulseWaApp.repo().getServerUrl(), r.id, checked);
                        } catch (Exception ignored) {}
                    });
                }
            });

            row.findViewById(R.id.btnDeleteAr).setOnClickListener(x -> {
                PulseWaApp.repo().deleteAutoReply(r.id);
                renderAutoReplies();
                if (PulseWaApp.repo().isLiveMode()) {
                    executor.execute(() -> {
                        try {
                            ApiClient.deleteAutoReply(PulseWaApp.repo().getServerUrl(), r.id);
                        } catch (Exception ignored) {}
                    });
                }
                Toast.makeText(getContext(), "Auto-reply deleted", Toast.LENGTH_SHORT).show();
            });

            autoRepliesList.addView(row);
        }
    }

    private void showAddAutoReplyDialog() {
        View view = LayoutInflater.from(getContext()).inflate(R.layout.dialog_new_autoreply, null);
        EditText etName = view.findViewById(R.id.etArName);
        Spinner spType = view.findViewById(R.id.spArMatchType);
        EditText etKeyword = view.findViewById(R.id.etArKeyword);
        EditText etReply = view.findViewById(R.id.etArReply);
        EditText etCooldown = view.findViewById(R.id.etArCooldown);

        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, MATCH_LABELS);
        spType.setAdapter(adapter);
        spType.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int pos, long id) {
                etKeyword.setVisibility("any".equals(MATCH_TYPES[pos]) ? View.GONE : View.VISIBLE);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        new AlertDialog.Builder(requireContext())
                .setTitle("Add Custom Auto-Reply")
                .setView(view)
                .setPositiveButton("Save", (d, w) -> {
                    String matchType = MATCH_TYPES[spType.getSelectedItemPosition()];
                    String keyword = etKeyword.getText().toString().trim();
                    String reply = etReply.getText().toString().trim();
                    if (reply.isEmpty()) {
                        Toast.makeText(getContext(), "Enter an auto-reply message", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!"any".equals(matchType) && keyword.isEmpty()) {
                        Toast.makeText(getContext(), "Enter keyword(s) or select Any message", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    int cooldown = 15;
                    try {
                        cooldown = Integer.parseInt(etCooldown.getText().toString().trim());
                    } catch (NumberFormatException ignored) {}

                    Models.AutoReplyRule created = PulseWaApp.repo().saveAutoReply(
                            etName.getText().toString(), matchType, keyword, reply, true, cooldown
                    );
                    renderAutoReplies();

                    if (PulseWaApp.repo().isLiveMode()) {
                        executor.execute(() -> {
                            try {
                                ApiClient.saveAutoReply(PulseWaApp.repo().getServerUrl(), new Models.AutoReplyRule(
                                        null, created.name, created.matchType, created.keyword, created.reply,
                                        true, created.skipGroups, created.cooldownMin, 0
                                ));
                                syncAutoRepliesFromServer();
                            } catch (Exception e) {
                                if (getActivity() != null) {
                                    getActivity().runOnUiThread(() ->
                                            Toast.makeText(getContext(), "Saved locally (server sync failed: " + e.getMessage() + ")", Toast.LENGTH_SHORT).show());
                                }
                            }
                        });
                    }
                    Toast.makeText(getContext(), "Custom auto-reply added", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void testAutoReply() {
        String sample = etTestAr.getText().toString().trim();
        if (sample.isEmpty()) {
            Toast.makeText(getContext(), "Enter a sample message to test", Toast.LENGTH_SHORT).show();
            return;
        }
        Models.AutoReplyRule matched = PulseWaApp.repo().matchAutoReply(sample);
        if (matched == null) {
            new AlertDialog.Builder(requireContext())
                    .setTitle("No Match")
                    .setMessage("No enabled auto-reply matched \"" + sample + "\".")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        String rendered = PulseWaApp.repo().renderTemplate(matched.reply, null, PulseWaApp.repo().getDefaultShareLink());
        new AlertDialog.Builder(requireContext())
                .setTitle("Matched: " + matched.name)
                .setMessage("Would reply automatically:\n\n" + rendered)
                .setPositiveButton("OK", null)
                .show();
    }

    private void loadTemplates() {
        List<Models.Template> list = PulseWaApp.repo().getTemplates();
        String[] names = new String[list.size()];
        for (int i = 0; i < list.size(); i++) names[i] = list.get(i).name;
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, names);
        spTemplate.setAdapter(adapter);
        if (!list.isEmpty() && etBody.getText().toString().isEmpty()) {
            etBody.setText(list.get(0).body);
        }
        spTemplate.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (pos >= 0 && pos < list.size()) {
                    etBody.setText(list.get(pos).body);
                    renderLinks();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        renderLinks();
    }

    private void renderLinks() {
        CrmRepository repo = PulseWaApp.repo();
        String body = etBody.getText().toString();
        String link = etLink.getText().toString().trim();
        List<Models.Conversation> chats = repo.getActiveChats();

        Models.Conversation sample = chats.isEmpty() ? null : chats.get(0);
        tvPreview.setText(repo.renderTemplate(body, sample, link));

        linksList.removeAllViews();
        int limit = Math.min(8, chats.size());
        for (int i = 0; i < limit; i++) {
            Models.Conversation c = chats.get(i);
            String rendered = repo.renderTemplate(body, c, link);
            String waUrl = CrmRepository.buildWaMeUrl(c.phone != null && !c.phone.isEmpty() ? c.phone : c.id, rendered);

            View row = LayoutInflater.from(getContext()).inflate(R.layout.item_share_link, linksList, false);
            TextView tvName = row.findViewById(R.id.tvShareContactName);
            TextView tvSub = row.findViewById(R.id.tvShareContactSub);
            tvName.setText(c.name);
            tvSub.setText(Models.stageLabel(c.stage) + " · " + c.phone);
            row.findViewById(R.id.btnOpenWaRow).setOnClickListener(x -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(waUrl)));
                } catch (Exception e) {
                    Toast.makeText(getContext(), "Unable to open WhatsApp", Toast.LENGTH_SHORT).show();
                }
            });
            linksList.addView(row);
        }
    }

    private void shareViaAndroidSheet() {
        String link = etLink.getText().toString().trim();
        PulseWaApp.repo().setDefaultShareLink(link);
        String msg = PulseWaApp.repo().renderTemplate(etBody.getText().toString(), null, link);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, msg);
        startActivity(Intent.createChooser(send, "Share via WhatsApp or other apps"));
    }

    private void showAddTemplateDialog() {
        View view = LayoutInflater.from(getContext()).inflate(R.layout.dialog_new_template, null);
        EditText etName = view.findViewById(R.id.etTplName);
        EditText etCat = view.findViewById(R.id.etTplCategory);
        EditText etTplBody = view.findViewById(R.id.etTplBody);
        new AlertDialog.Builder(requireContext())
                .setTitle("New Message Template")
                .setView(view)
                .setPositiveButton("Save", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    String body = etTplBody.getText().toString().trim();
                    if (name.isEmpty() || body.isEmpty()) return;
                    PulseWaApp.repo().addTemplate(name, etCat.getText().toString().trim(), body);
                    loadTemplates();
                    Toast.makeText(getContext(), "Template saved", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
