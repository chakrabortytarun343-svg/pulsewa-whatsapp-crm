package com.pulsewa.crm.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;
import com.pulsewa.crm.ChatActivity;
import com.pulsewa.crm.PulseWaApp;
import com.pulsewa.crm.R;
import com.pulsewa.crm.data.ApiClient;
import com.pulsewa.crm.data.Models;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class InboxFragment extends Fragment {
    private ChatAdapter adapter;
    private String currentBucket = "all";
    private String currentQuery = "";
    private TextView tvEmpty;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_inbox, container, false);
        RecyclerView rv = v.findViewById(R.id.rvChats);
        tvEmpty = v.findViewById(R.id.tvEmptyInbox);
        EditText etSearch = v.findViewById(R.id.etSearchChats);
        ChipGroup chipGroup = v.findViewById(R.id.chipGroupBuckets);

        adapter = new ChatAdapter(chat -> {
            Intent intent = new Intent(getContext(), ChatActivity.class);
            intent.putExtra(ChatActivity.EXTRA_CHAT_ID, chat.id);
            startActivity(intent);
        });
        rv.setLayoutManager(new LinearLayoutManager(getContext()));
        rv.setAdapter(adapter);

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s.toString();
                refreshList();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        chipGroup.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) currentBucket = "all";
            else {
                int id = ids.get(0);
                if (id == R.id.chipUnread) currentBucket = "unread";
                else if (id == R.id.chipNeedsReply) currentBucket = "needs_reply";
                else if (id == R.id.chipStarred) currentBucket = "starred";
                else currentBucket = "all";
            }
            refreshList();
        });

        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (PulseWaApp.repo().isLiveMode()) {
            syncLiveChats();
        } else {
            refreshList();
        }
    }

    private void syncLiveChats() {
        String url = PulseWaApp.repo().getServerUrl();
        executor.execute(() -> {
            try {
                List<Models.Conversation> live = ApiClient.fetchConversations(url, "live");
                PulseWaApp.repo().replaceLiveChats(live);
                if (getActivity() != null) {
                    getActivity().runOnUiThread(this::refreshList);
                }
            } catch (Exception e) {
                if (getActivity() != null) {
                    getActivity().runOnUiThread(() -> {
                        Toast.makeText(getContext(), "Could not sync live chats: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        refreshList();
                    });
                }
            }
        });
    }

    private void refreshList() {
        List<Models.Conversation> list = PulseWaApp.repo().filterChats(currentQuery, currentBucket);
        adapter.submitList(list);
        tvEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
