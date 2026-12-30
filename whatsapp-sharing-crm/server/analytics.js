import { PIPELINE_STAGES } from './store.js';

function dayKey(date) {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

function shortDayLabel(date) {
  return date.toLocaleDateString('en-IN', { day: 'numeric', month: 'short' });
}

function median(values) {
  if (!values.length) return 0;
  const sorted = [...values].sort((a, b) => a - b);
  const mid = Math.floor(sorted.length / 2);
  return sorted.length % 2 === 0 ? (sorted[mid - 1] + sorted[mid]) / 2 : sorted[mid];
}

export function computeAnalytics(dataset, campaigns = [], rangeDays = 14) {
  const days = Math.max(1, Math.min(90, Number(rangeDays) || 14));
  const now = new Date();
  const windowStart = new Date(now);
  windowStart.setHours(0, 0, 0, 0);
  windowStart.setDate(windowStart.getDate() - (days - 1));

  const prevStart = new Date(windowStart);
  prevStart.setDate(prevStart.getDate() - days);

  const chats = Object.values(dataset?.chats || {});
  const dailyMap = new Map();
  for (let i = 0; i < days; i++) {
    const d = new Date(windowStart);
    d.setDate(windowStart.getDate() + i);
    dailyMap.set(dayKey(d), {
      date: dayKey(d),
      label: shortDayLabel(d),
      inbound: 0,
      outbound: 0,
      total: 0,
    });
  }

  // 7 rows (Mon=0 .. Sun=6) x 24 cols (hours 0..23)
  const heatmap = Array.from({ length: 7 }, () => Array(24).fill(0));
  const responseTimes = [];
  const prevResponseTimes = [];

  let inbound = 0;
  let outbound = 0;
  let prevInbound = 0;
  let prevOutbound = 0;
  let unreadConversations = 0;
  let needsReplyCount = 0;
  let activeConversations = 0;
  let pipelineValue = 0;
  let wonCount = 0;
  let wonValue = 0;

  const stageCounts = {};
  const stageValues = {};
  for (const s of PIPELINE_STAGES) {
    stageCounts[s.key] = 0;
    stageValues[s.key] = 0;
  }

  const tagCounts = new Map();
  const agentMap = new Map();
  const contactActivity = [];

  for (const chat of chats) {
    const stageKey = stageCounts[chat.stage] !== undefined ? chat.stage : 'new';
    stageCounts[stageKey] += 1;
    stageValues[stageKey] += Number(chat.dealValue || 0);

    if (stageKey === 'won') {
      wonCount += 1;
      wonValue += Number(chat.dealValue || 0);
    } else if (stageKey !== 'lost') {
      pipelineValue += Number(chat.dealValue || 0);
    }

    if ((chat.unreadCount || 0) > 0) unreadConversations += 1;
    if (!chat.lastMessageFromMe && (chat.messages?.length || 0) > 0) needsReplyCount += 1;

    for (const tag of chat.tags || []) {
      tagCounts.set(tag, (tagCounts.get(tag) || 0) + 1);
    }

    const owner = chat.owner || 'Unassigned';
    if (!agentMap.has(owner)) {
      agentMap.set(owner, { agent: owner, chats: 0, unread: 0, wonValue: 0, responses: [] });
    }
    const agentStat = agentMap.get(owner);
    agentStat.chats += 1;
    if ((chat.unreadCount || 0) > 0) agentStat.unread += 1;
    if (stageKey === 'won') agentStat.wonValue += Number(chat.dealValue || 0);

    const msgs = [...(chat.messages || [])].sort(
      (a, b) => new Date(a.timestamp) - new Date(b.timestamp)
    );

    let chatActiveInWindow = false;
    let chatMsgsInWindow = 0;
    let lastInboundTs = null;

    for (const msg of msgs) {
      const ts = new Date(msg.timestamp);
      const inCurrent = ts >= windowStart;
      const inPrev = ts >= prevStart && ts < windowStart;

      if (inCurrent) {
        chatActiveInWindow = true;
        chatMsgsInWindow += 1;
        const bucket = dailyMap.get(dayKey(ts));
        if (bucket) {
          if (msg.fromMe) bucket.outbound += 1;
          else bucket.inbound += 1;
          bucket.total += 1;
        }
        if (msg.fromMe) outbound += 1;
        else {
          inbound += 1;
          const dow = (ts.getDay() + 6) % 7; // Mon=0..Sun=6
          heatmap[dow][ts.getHours()] += 1;
        }
      } else if (inPrev) {
        if (msg.fromMe) prevOutbound += 1;
        else prevInbound += 1;
      }

      if (!msg.fromMe) {
        if (lastInboundTs === null) lastInboundTs = ts;
      } else if (lastInboundTs !== null) {
        const diffMin = Math.max(0.5, (ts - lastInboundTs) / 60000);
        if (diffMin <= 24 * 60) {
          if (inCurrent) {
            responseTimes.push(diffMin);
            agentStat.responses.push(diffMin);
          } else if (inPrev) {
            prevResponseTimes.push(diffMin);
          }
        }
        lastInboundTs = null;
      }
    }

    if (chatActiveInWindow) activeConversations += 1;

    contactActivity.push({
      id: chat.id,
      name: chat.name,
      company: chat.company || '',
      stage: stageKey,
      dealValue: Number(chat.dealValue || 0),
      messageCount: msgs.length,
      recentMessages: chatMsgsInWindow,
      unreadCount: chat.unreadCount || 0,
      lastMessageAt: chat.lastMessageAt,
    });
  }

  const totalMessages = inbound + outbound;
  const prevTotalMessages = prevInbound + prevOutbound;
  const avgFirstResponseMin = responseTimes.length
    ? responseTimes.reduce((s, v) => s + v, 0) / responseTimes.length
    : 0;
  const prevAvgResponseMin = prevResponseTimes.length
    ? prevResponseTimes.reduce((s, v) => s + v, 0) / prevResponseTimes.length
    : 0;

  const responseBuckets = [
    { label: '< 5 min', count: responseTimes.filter((v) => v < 5).length },
    { label: '5–15 min', count: responseTimes.filter((v) => v >= 5 && v < 15).length },
    { label: '15–60 min', count: responseTimes.filter((v) => v >= 15 && v < 60).length },
    { label: '1–4 hr', count: responseTimes.filter((v) => v >= 60 && v < 240).length },
    { label: '> 4 hr', count: responseTimes.filter((v) => v >= 240).length },
  ];

  const under5MinPct = responseTimes.length
    ? Math.round((responseBuckets[0].count / responseTimes.length) * 100)
    : 0;

  const closedTotal = wonCount + (stageCounts.lost || 0);
  const conversionRate = closedTotal > 0 ? Math.round((wonCount / closedTotal) * 100) : chats.length ? Math.round((wonCount / chats.length) * 100) : 0;

  const replyRate = inbound > 0 ? Math.min(100, Math.round((outbound / inbound) * 100)) : 0;
  const messageDeltaPct = prevTotalMessages > 0
    ? Math.round(((totalMessages - prevTotalMessages) / prevTotalMessages) * 100)
    : null;
  const responseDeltaMin = prevAvgResponseMin > 0 && avgFirstResponseMin > 0
    ? Number((avgFirstResponseMin - prevAvgResponseMin).toFixed(1))
    : null;

  const pipeline = PIPELINE_STAGES.map((stage) => ({
    ...stage,
    count: stageCounts[stage.key] || 0,
    value: stageValues[stage.key] || 0,
    sharePct: chats.length ? Math.round(((stageCounts[stage.key] || 0) / chats.length) * 100) : 0,
  }));

  const tagBreakdown = Array.from(tagCounts.entries())
    .map(([tag, count]) => ({
      tag,
      count,
      pct: chats.length ? Math.round((count / chats.length) * 100) : 0,
    }))
    .sort((a, b) => b.count - a.count);

  const agentWorkload = Array.from(agentMap.values())
    .map((a) => ({
      agent: a.agent,
      chats: a.chats,
      unread: a.unread,
      wonValue: a.wonValue,
      avgResponseMin: a.responses.length
        ? Math.round(a.responses.reduce((s, v) => s + v, 0) / a.responses.length)
        : 0,
    }))
    .sort((a, b) => b.chats - a.chats);

  const topContacts = contactActivity
    .sort((a, b) => b.recentMessages - a.recentMessages || b.dealValue - a.dealValue)
    .slice(0, 6);

  const campaignRecipients = campaigns.reduce((s, c) => s + Number(c.totalRecipients || 0), 0);
  const campaignSent = campaigns.reduce((s, c) => s + Number(c.sentCount || 0), 0);
  const campaignReplies = campaigns.reduce((s, c) => s + Number(c.repliesCount || 0), 0);

  return {
    rangeDays: days,
    generatedAt: new Date().toISOString(),
    kpis: {
      totalConversations: chats.length,
      activeConversations,
      unreadConversations,
      needsReplyCount,
      totalMessages,
      inboundMessages: inbound,
      outboundMessages: outbound,
      messageDeltaPct,
      replyRate,
      avgFirstResponseMin: Number(avgFirstResponseMin.toFixed(1)),
      medianResponseMin: Number(median(responseTimes).toFixed(1)),
      responseDeltaMin,
      under5MinPct,
      pipelineValue,
      wonValue,
      wonCount,
      conversionRate,
      campaignsCount: campaigns.length,
      campaignRecipients,
      campaignDeliveryRate: campaignRecipients ? Math.round((campaignSent / campaignRecipients) * 100) : 0,
      campaignReplyRate: campaignSent ? Math.round((campaignReplies / campaignSent) * 100) : 0,
    },
    dailySeries: Array.from(dailyMap.values()),
    hourlyHeatmap: heatmap,
    responseBuckets,
    pipeline,
    tagBreakdown,
    agentWorkload,
    topContacts,
  };
}
