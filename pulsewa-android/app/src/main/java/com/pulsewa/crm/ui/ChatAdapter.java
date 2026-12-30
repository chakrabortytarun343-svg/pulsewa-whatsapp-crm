package com.pulsewa.crm.ui;

import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.pulsewa.crm.R;
import com.pulsewa.crm.data.CrmRepository;
import com.pulsewa.crm.data.Models;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.VH> {
    public interface OnChatClick {
        void onClick(Models.Conversation chat);
    }

    private final List<Models.Conversation> items = new ArrayList<>();
    private final OnChatClick listener;
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("d MMM", Locale.getDefault());

    public ChatAdapter(OnChatClick listener) {
        this.listener = listener;
    }

    public void submitList(List<Models.Conversation> list) {
        items.clear();
        if (list != null) items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_chat, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        Models.Conversation c = items.get(pos);
        h.avatar.setText(CrmRepository.initials(c.name));
        h.name.setText((c.starred ? "★ " : "") + c.name);
        long diff = System.currentTimeMillis() - c.lastMessageAtMs;
        h.time.setText(diff < 86_400_000L ? timeFmt.format(new Date(c.lastMessageAtMs)) : dateFmt.format(new Date(c.lastMessageAtMs)));
        h.snippet.setText((c.lastMessageFromMe ? "You: " : "") + (c.lastMessageText == null ? "" : c.lastMessageText));

        String stageLabel = Models.stageLabel(c.stage);
        h.stageChip.setText(stageLabel + " · " + CrmRepository.formatINR(c.dealValue));
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(99f);
        gd.setColor((Models.stageColor(c.stage) & 0x00FFFFFF) | 0x20000000);
        h.stageChip.setBackground(gd);
        h.stageChip.setTextColor(Models.stageColor(c.stage));

        if (c.unreadCount > 0) {
            h.unread.setVisibility(View.VISIBLE);
            h.unread.setText(String.valueOf(c.unreadCount));
        } else {
            h.unread.setVisibility(View.GONE);
        }

        h.itemView.setOnClickListener(v -> listener.onClick(c));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView avatar, name, time, snippet, stageChip, unread;

        VH(@NonNull View v) {
            super(v);
            avatar = v.findViewById(R.id.tvAvatar);
            name = v.findViewById(R.id.tvChatName);
            time = v.findViewById(R.id.tvChatTime);
            snippet = v.findViewById(R.id.tvChatSnippet);
            stageChip = v.findViewById(R.id.tvStageChip);
            unread = v.findViewById(R.id.tvUnreadBadge);
        }
    }
}
