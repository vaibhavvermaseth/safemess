import React, { useState, useEffect, useRef, useMemo } from 'react';
import {
  Search,
  Hash,
  Command,
  Moon,
  Sun,
  PanelRight,
  Paperclip,
  Send,
  Check,
  CheckCheck,
  Copy,
  Reply,
  Pin,
  Smile,
  Code,
  FileText,
  Download,
  Bell,
  BellOff,
  Lock,
  CornerDownLeft,
  X,
  Plus,
  Terminal,
  Sparkles,
  ChevronRight,
  Circle,
  SlidersHorizontal,
  ArrowUp,
  Eye
} from 'lucide-react';

/**
 * RELAY — Tactile, High-Craft Engineering & Product Messaging Client
 * Aesthetic: Paper (#F8F8F7) / Obsidian (#111113), 1px hairline borders,
 * zero drop-shadow bloat, forest-sage accent (#15803D), tabular-nums.
 */

const WORKSPACES = [
  { id: 'relay', monogram: 'R', name: 'Relay Engineering', role: 'Core Systems' },
  { id: 'design', monogram: 'D', name: 'Design Systems', role: 'Foundations' },
  { id: 'ops', monogram: 'O', name: 'Ops & Infra', role: 'Production' },
];

const INITIAL_CONVERSATIONS = [
  {
    id: 'elena',
    workspaceId: 'relay',
    type: 'dm',
    pinned: true,
    name: 'Elena Rostova',
    handle: '@elena',
    role: 'Staff Rendering Engineer',
    status: 'online',
    statusNote: 'Profiling frame compositor',
    unreadCount: 2,
    lastTimestamp: '11:42 AM',
    isTyping: false,
    avatarBg: '#27272A',
    avatarInitials: 'ER',
    autoReplies: [
      "Just pushed the updated frame budget telemetry to staging. The 99th percentile dropped from 14.2ms to 6.8ms on M2 Pro.",
      "Let me know if you want to pair on the glyph atlas eviction pass after standup—I think we can shave another 1.1ms off cold scroll."
    ],
    sharedFiles: [
      { id: 'f1', name: 'sync_engine_trace.json', size: '142 KB', date: 'Today, 11:39 AM', type: 'trace' },
      { id: 'f2', name: 'compositor_flamegraph.svg', size: '318 KB', date: 'Yesterday', type: 'svg' },
      { id: 'f3', name: 'glyph_atlas_diff.patch', size: '18 KB', date: 'Nov 29', type: 'diff' },
    ],
    messages: [
      {
        id: 'm1',
        senderId: 'elena',
        senderName: 'Elena Rostova',
        senderInitials: 'ER',
        timestamp: '11:34 AM',
        dateGroup: 'Today, December 2',
        text: "Morning. Did you get a chance to look at the frame pacing regression on high-refresh displays when switching threads rapidly?",
        reactions: [],
        pinned: false,
      },
      {
        id: 'm2',
        senderId: 'me',
        senderName: 'You',
        senderInitials: 'AK',
        timestamp: '11:36 AM',
        dateGroup: 'Today, December 2',
        text: "Yeah, traced it down to synchronous layout invalidation inside the virtualized list whenever the unread divider unmounts.",
        reactions: [{ emoji: '👍', count: 1, active: false }],
        pinned: false,
      },
      {
        id: 'm3',
        senderId: 'elena',
        senderName: 'Elena Rostova',
        senderInitials: 'ER',
        timestamp: '11:39 AM',
        dateGroup: 'Today, December 2',
        text: "That tracks. I captured a 4-second trace right as the viewport settles—you can see `recalculateStyle` spiking right after the state commit:",
        attachment: {
          name: 'sync_engine_trace.json',
          size: '142 KB',
          meta: 'Chrome Trace · 240fps capture · 4.12s',
          previewLines: [
            '{ "traceEvents": [',
            '  { "name": "CommitThreadSwitch", "dur": 1840, "ph": "X", "tid": 1 },',
            '  { "name": "RecalculateStyle",   "dur": 9420, "ph": "X", "tid": 1 },',
            '  { "name": "CompositeLayers",    "dur": 1120, "ph": "X", "tid": 2 }',
            '] }'
          ]
        },
        reactions: [],
        pinned: true,
      },
      {
        id: 'm4',
        senderId: 'elena',
        senderName: 'Elena Rostova',
        senderInitials: 'ER',
        timestamp: '11:41 AM',
        dateGroup: 'Today, December 2',
        text: "If we batch the scroll anchor restoration inside a pre-paint microtask and pin container containment, the spike disappears completely:",
        codeBlock: {
          language: 'typescript',
          filename: 'viewportAnchor.ts',
          code: `export function commitScrollAnchor(container: HTMLElement, offset: number) {
  container.style.contain = 'strict';
  queueMicrotask(() => {
    container.scrollTop = offset;
    container.style.contain = 'content';
  });
}`
        },
        reactions: [{ emoji: '🎯', count: 1, active: true }],
        pinned: false,
      },
      {
        id: 'm5',
        senderId: 'elena',
        senderName: 'Elena Rostova',
        senderInitials: 'ER',
        timestamp: '11:42 AM',
        dateGroup: 'Today, December 2',
        text: "Tested across 10k messages on Safari 18 and Chromium—zero dropped frames.",
        reactions: [],
        pinned: false,
      }
    ]
  },
  {
    id: 'core-arch',
    workspaceId: 'relay',
    type: 'channel',
    pinned: true,
    name: 'core-architecture',
    topic: 'Local-first storage, CRDT state convergence & wire protocol',
    memberCount: 14,
    unreadCount: 0,
    lastTimestamp: '10:18 AM',
    isTyping: true,
    typingUser: 'Marcus',
    autoReplies: [
      "Agreed—keeping the vector clock delta compact under 128 bytes keeps IndexedDB write amplification negligible even on mobile.",
      "I'll open a short RFC in Linear before EOD with the benchmark numbers from the SQLite WAL test."
    ],
    sharedFiles: [
      { id: 'f4', name: 'hlc_clock_spec.md', size: '24 KB', date: 'Dec 1', type: 'doc' },
      { id: 'f5', name: 'wal_compaction_bench.csv', size: '88 KB', date: 'Nov 28', type: 'csv' },
    ],
    messages: [
      {
        id: 'ca1',
        senderId: 'marcus',
        senderName: 'Marcus Vance',
        senderInitials: 'MV',
        timestamp: '10:04 AM',
        dateGroup: 'Today, December 2',
        text: "Quick heads-up: we caught an edge case in the Hybrid Logical Clock tie-breaker when two offline clients reconnect within the same millisecond window.",
        reactions: [{ emoji: '👀', count: 3, active: false }],
        pinned: false,
      },
      {
        id: 'ca2',
        senderId: 'devon',
        senderName: 'Devon Lin',
        senderInitials: 'DL',
        timestamp: '10:11 AM',
        dateGroup: 'Today, December 2',
        quote: {
          senderName: 'Marcus Vance',
          text: 'we caught an edge case in the Hybrid Logical Clock tie-breaker when two offline clients reconnect...'
        },
        text: "Are we sorting lexicographically by `nodeId` after the logical counter increments, or falling back to server ingestion sequence?",
        reactions: [],
        pinned: false,
      },
      {
        id: 'ca3',
        senderId: 'marcus',
        senderName: 'Marcus Vance',
        senderInitials: 'MV',
        timestamp: '10:18 AM',
        dateGroup: 'Today, December 2',
        text: "Lexicographical `nodeId` order on the client so reads remain deterministic before the ack packet returns. Server only validates monotonicity.",
        reactions: [{ emoji: '✓', count: 2, active: true }],
        pinned: true,
      }
    ]
  },
  {
    id: 'priya',
    workspaceId: 'relay',
    type: 'dm',
    pinned: false,
    name: 'Priya Nair',
    handle: '@priya',
    role: 'Principal Product Designer',
    status: 'focus',
    statusNote: 'In design critique until 2:30 PM',
    unreadCount: 1,
    lastTimestamp: 'Yesterday',
    isTyping: false,
    avatarBg: '#3F3F46',
    avatarInitials: 'PN',
    autoReplies: [
      "Updated the token table—hairline dividers now step down cleanly from #E5E5E2 in Paper to #27272A in Obsidian with zero chroma shift.",
      "Let's keep the active indicator strictly forest-sage (#15803D) so unread states scan immediately without competing with code syntax."
    ],
    sharedFiles: [
      { id: 'f6', name: 'surface_contrast_matrix.json', size: '12 KB', date: 'Yesterday', type: 'trace' },
    ],
    messages: [
      {
        id: 'p1',
        senderId: 'priya',
        senderName: 'Priya Nair',
        senderInitials: 'PN',
        timestamp: '4:50 PM',
        dateGroup: 'Yesterday, December 1',
        text: "Audited every surface contrast ratio across Paper and Obsidian modes. Reduced the sidebar fill delta by 2% so the canvas feels carved from a single sheet rather than stacked cards.",
        reactions: [{ emoji: '✨', count: 1, active: false }],
        pinned: true,
      },
      {
        id: 'p2',
        senderId: 'priya',
        senderName: 'Priya Nair',
        senderInitials: 'PN',
        timestamp: '4:52 PM',
        dateGroup: 'Yesterday, December 1',
        text: "Also tightened the message vertical rhythm: 2px intra-group stack, 14px between speaker turns. Feels much calmer when scanning long incident threads.",
        reactions: [],
        pinned: false,
      }
    ]
  },
  {
    id: 'marcus',
    workspaceId: 'relay',
    type: 'dm',
    pinned: false,
    name: 'Marcus Vance',
    handle: '@marcus',
    role: 'Distributed Systems Lead',
    status: 'online',
    statusNote: 'Benchmarking WebSocket framing',
    unreadCount: 0,
    lastTimestamp: 'Yesterday',
    isTyping: false,
    avatarBg: '#18181B',
    avatarInitials: 'MV',
    autoReplies: [
      "Binary frame packing cut payload overhead by 61% on initial workspace hydration.",
      "Ping me whenever you're ready to merge the branch—CI is green."
    ],
    sharedFiles: [
      { id: 'f7', name: 'ws_binary_codec.rs', size: '31 KB', date: 'Nov 30', type: 'code' },
    ],
    messages: [
      {
        id: 'mv1',
        senderId: 'me',
        senderName: 'You',
        senderInitials: 'AK',
        timestamp: '2:14 PM',
        dateGroup: 'Yesterday, December 1',
        text: "How is the zero-copy msgpack decoder holding up under reconnect bursts?",
        reactions: [],
        pinned: false,
      },
      {
        id: 'mv2',
        senderId: 'marcus',
        senderName: 'Marcus Vance',
        senderInitials: 'MV',
        timestamp: '2:19 PM',
        dateGroup: 'Yesterday, December 1',
        text: "Rock solid. 5,000 queued deltas hydrate in 11ms flat with zero GC pauses.",
        reactions: [{ emoji: '⚡', count: 1, active: true }],
        pinned: false,
      }
    ]
  },
  {
    id: 'release-v24',
    workspaceId: 'relay',
    type: 'channel',
    pinned: false,
    name: 'release-v2.4',
    topic: 'Desktop v2.4.0-rc3 rollout checklist & notarization',
    memberCount: 9,
    unreadCount: 0,
    lastTimestamp: 'Mon',
    isTyping: false,
    autoReplies: [
      "macOS universal binary notarization cleared Apple's gatekeeper check in 48 seconds.",
    ],
    sharedFiles: [
      { id: 'f8', name: 'changelog_v2.4.0.md', size: '9 KB', date: 'Mon', type: 'doc' },
    ],
    messages: [
      {
        id: 'rel1',
        senderId: 'soren',
        senderName: 'Soren Lindqvist',
        senderInitials: 'SL',
        timestamp: '5:08 PM',
        dateGroup: 'Monday, November 30',
        text: "RC3 builds are signed and staged on the canary channel. Cold startup on macOS Sequoia is down to 190ms.",
        reactions: [{ emoji: '🚀', count: 4, active: false }],
        pinned: true,
      }
    ]
  },
  {
    id: 'tokens-audit',
    workspaceId: 'design',
    type: 'channel',
    pinned: true,
    name: 'typography-scale',
    topic: 'Optical sizing, tabular numerals & monospace alignment',
    memberCount: 7,
    unreadCount: 1,
    lastTimestamp: '9:15 AM',
    isTyping: false,
    autoReplies: [
      "Confirmed: `font-variant-numeric: tabular-nums` is now enforced globally on timestamps, file sizes, and unread badges.",
    ],
    sharedFiles: [],
    messages: [
      {
        id: 'ds1',
        senderId: 'priya',
        senderName: 'Priya Nair',
        senderInitials: 'PN',
        timestamp: '9:15 AM',
        dateGroup: 'Today, December 2',
        text: "Locked the body size at 13.5px (`0.84375rem`) with a 1.48 line-height and -0.006em tracking. Gives crisp density without feeling cramped.",
        reactions: [{ emoji: '👍', count: 2, active: true }],
        pinned: true,
      }
    ]
  },
  {
    id: 'edge-routing',
    workspaceId: 'ops',
    type: 'channel',
    pinned: true,
    name: 'edge-pop-telemetry',
    topic: 'Anycast PoP failover & regional TLS handshake p95',
    memberCount: 11,
    unreadCount: 0,
    lastTimestamp: '8:40 AM',
    isTyping: false,
    autoReplies: [
      "BOM and SIN edge nodes are both reporting sub-18ms TLS 1.3 0-RTT resumption.",
    ],
    sharedFiles: [],
    messages: [
      {
        id: 'op1',
        senderId: 'marcus',
        senderName: 'Marcus Vance',
        senderInitials: 'MV',
        timestamp: '8:40 AM',
        dateGroup: 'Today, December 2',
        text: "All 28 global edge PoPs running the new QUIC datagram relay cleanly. Zero packet loss spikes over the last 72h.",
        reactions: [],
        pinned: false,
      }
    ]
  }
];

const SLASH_COMMANDS = [
  {
    cmd: '/code',
    label: 'Insert code block',
    desc: 'Append a syntax-styled monospace snippet',
    insertText: '```ts\nconst latencyBudgetMs = 8.33;\n```'
  },
  {
    cmd: '/status',
    label: 'Share live focus status',
    desc: 'Post your current engineering focus state',
    insertText: 'Status update: Deep work on frame pacing & local-first sync queue until 15:00.'
  },
  {
    cmd: '/snippet',
    label: 'Attach trace snapshot',
    desc: 'Embed a lightweight telemetry diagnostic block',
    insertText: '[Trace Snapshot · p50: 1.4ms | p99: 6.2ms | heap: 41.8 MB]'
  }
];

const QUICK_REACTIONS = ['👍', '🎯', '👀', '✓', '⚡'];

export default function App() {
  // Theme state: 'paper' (warm alabaster light) | 'obsidian' (deep matte charcoal dark)
  const [theme, setTheme] = useState('paper');
  const isDark = theme === 'obsidian';

  // Workspace & Conversation navigation
  const [activeWorkspaceId, setActiveWorkspaceId] = useState('relay');
  const [conversations, setConversations] = useState(INITIAL_CONVERSATIONS);
  const [activeConvId, setActiveConvId] = useState('elena');
  const [sidebarFilter, setSidebarFilter] = useState('All'); // 'All' | 'Unread' | 'Direct' | 'Channels'
  const [sidebarSearch, setSidebarSearch] = useState('');

  // Right Context Drawer
  const [rightDrawerOpen, setRightDrawerOpen] = useState(true);
  const [mutedIds, setMutedIds] = useState({});

  // In-thread search
  const [threadSearchOpen, setThreadSearchOpen] = useState(false);
  const [threadSearchQuery, setThreadSearchQuery] = useState('');

  // Composer state
  const [draft, setDraft] = useState('');
  const [replyingTo, setReplyingTo] = useState(null);
  const [showFormattingBar, setShowFormattingBar] = useState(false);
  const [attachedMockFile, setAttachedMockFile] = useState(null);
  const [slashIndex, setSlashIndex] = useState(0);

  // Interactive UI overlays
  const [commandPaletteOpen, setCommandPaletteOpen] = useState(false);
  const [paletteQuery, setPaletteQuery] = useState('');
  const [copiedId, setCopiedId] = useState(null);
  const [previewFile, setPreviewFile] = useState(null);
  const [toastMessage, setToastMessage] = useState(null);
  const [userStatus, setUserStatus] = useState('online'); // 'online' | 'focus'

  // Refs
  const sidebarSearchRef = useRef(null);
  const composerRef = useRef(null);
  const messagesEndRef = useRef(null);
  const paletteInputRef = useRef(null);

  const activeConv = useMemo(
    () => conversations.find((c) => c.id === activeConvId) || conversations[0],
    [conversations, activeConvId]
  );

  // Show subtle non-intrusive status toast
  const triggerToast = (msg) => {
    setToastMessage(msg);
    setTimeout(() => {
      setToastMessage((prev) => (prev === msg ? null : prev));
    }, 2400);
  };

  // Switch workspace cleanly
  const handleSelectWorkspace = (wsId) => {
    setActiveWorkspaceId(wsId);
    const firstInWs = conversations.find((c) => c.workspaceId === wsId);
    if (firstInWs) {
      selectConversation(firstInWs.id);
    }
  };

  // Select conversation and clear unread count
  const selectConversation = (convId) => {
    setActiveConvId(convId);
    setReplyingTo(null);
    setThreadSearchOpen(false);
    setThreadSearchQuery('');
    setConversations((prev) =>
      prev.map((c) => (c.id === convId ? { ...c, unreadCount: 0 } : c))
    );
  };

  // Keyboard shortcuts: Cmd+K, Cmd+I, '/', Escape
  useEffect(() => {
    const handleKeyDown = (e) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setCommandPaletteOpen((prev) => !prev);
        setPaletteQuery('');
      } else if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'i') {
        e.preventDefault();
        setRightDrawerOpen((prev) => !prev);
      } else if (
        e.key === '/' &&
        document.activeElement?.tagName !== 'TEXTAREA' &&
        document.activeElement?.tagName !== 'INPUT'
      ) {
        e.preventDefault();
        sidebarSearchRef.current?.focus();
      } else if (e.key === 'Escape') {
        setCommandPaletteOpen(false);
        setPreviewFile(null);
        setReplyingTo(null);
        if (threadSearchOpen) {
          setThreadSearchOpen(false);
          setThreadSearchQuery('');
        }
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [threadSearchOpen]);

  // Focus command palette input when opened
  useEffect(() => {
    if (commandPaletteOpen) {
      setTimeout(() => paletteInputRef.current?.focus(), 20);
    }
  }, [commandPaletteOpen]);

  // Auto-scroll message stream on new messages
  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [activeConv?.messages?.length, activeConv?.isTyping]);

  // Auto-resize composer textarea
  useEffect(() => {
    if (composerRef.current) {
      composerRef.current.style.height = 'auto';
      composerRef.current.style.height = `${Math.min(composerRef.current.scrollHeight, 160)}px`;
    }
  }, [draft]);

  // Filtered conversations for sidebar
  const filteredConversations = useMemo(() => {
    return conversations.filter((c) => {
      if (c.workspaceId !== activeWorkspaceId) return false;
      if (sidebarFilter === 'Unread' && c.unreadCount === 0) return false;
      if (sidebarFilter === 'Direct' && c.type !== 'dm') return false;
      if (sidebarFilter === 'Channels' && c.type !== 'channel') return false;
      if (sidebarSearch.trim() !== '') {
        const q = sidebarSearch.toLowerCase();
        const matchName = c.name.toLowerCase().includes(q);
        const matchMsg = c.messages.some((m) => m.text.toLowerCase().includes(q));
        return matchName || matchMsg;
      }
      return true;
    });
  }, [conversations, activeWorkspaceId, sidebarFilter, sidebarSearch]);

  const pinnedConversations = filteredConversations.filter((c) => c.pinned);
  const recentConversations = filteredConversations.filter((c) => !c.pinned);

  // Slash command matching
  const matchingSlashCommands = useMemo(() => {
    if (!draft.startsWith('/')) return [];
    const token = draft.split(/\s/)[0].toLowerCase();
    return SLASH_COMMANDS.filter((s) => s.cmd.startsWith(token));
  }, [draft]);

  // Copy helper
  const handleCopyText = (text, id) => {
    navigator.clipboard?.writeText(text);
    setCopiedId(id);
    triggerToast('Copied to clipboard');
    setTimeout(() => setCopiedId(null), 1600);
  };

  // Toggle reaction on message
  const handleToggleReaction = (messageId, emoji) => {
    setConversations((prev) =>
      prev.map((conv) => {
        if (conv.id !== activeConv.id) return conv;
        return {
          ...conv,
          messages: conv.messages.map((msg) => {
            if (msg.id !== messageId) return msg;
            const existing = msg.reactions.find((r) => r.emoji === emoji);
            let nextReactions;
            if (existing) {
              if (existing.active) {
                nextReactions =
                  existing.count > 1
                    ? msg.reactions.map((r) =>
                        r.emoji === emoji ? { ...r, count: r.count - 1, active: false } : r
                      )
                    : msg.reactions.filter((r) => r.emoji !== emoji);
              } else {
                nextReactions = msg.reactions.map((r) =>
                  r.emoji === emoji ? { ...r, count: r.count + 1, active: true } : r
                );
              }
            } else {
              nextReactions = [...msg.reactions, { emoji, count: 1, active: true }];
            }
            return { ...msg, reactions: nextReactions };
          }),
        };
      })
    );
  };

  // Toggle pin on message
  const handleTogglePin = (messageId) => {
    setConversations((prev) =>
      prev.map((conv) => {
        if (conv.id !== activeConv.id) return conv;
        return {
          ...conv,
          messages: conv.messages.map((msg) =>
            msg.id === messageId ? { ...msg, pinned: !msg.pinned } : msg
          ),
        };
      })
    );
    triggerToast('Updated pinned messages');
  };

  // Format timestamp
  const formatNowTime = () => {
    const now = new Date();
    return now.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
  };

  // Send message & trigger realistic context-aware delayed reply
  const handleSendMessage = () => {
    const trimmed = draft.trim();
    if (!trimmed && !attachedMockFile) return;

    const targetConvId = activeConv.id;
    const timestamp = formatNowTime();

    // Parse inline fenced code block if present
    let messageText = trimmed;
    let codeBlock = null;
    const fenceMatch = trimmed.match(/```(\w+)?\n([\s\S]*?)```/);
    if (fenceMatch) {
      codeBlock = {
        language: fenceMatch[1] || 'typescript',
        filename: 'snippet.ts',
        code: fenceMatch[2].trim(),
      };
      messageText = trimmed.replace(fenceMatch[0], '').trim() || 'Shared a code snippet:';
    }

    const newMsg = {
      id: `msg-${Date.now()}`,
      senderId: 'me',
      senderName: 'You',
      senderInitials: 'AK',
      timestamp,
      dateGroup: 'Today, December 2',
      text: messageText,
      codeBlock,
      attachment: attachedMockFile
        ? {
            name: attachedMockFile.name,
            size: attachedMockFile.size,
            meta: 'Local attachment · Verified checksum',
            previewLines: [
              '// Attached diagnostic snapshot',
              '{"status":"ok","frameTimeMs":4.18,"droppedFrames":0}'
            ],
          }
        : null,
      quote: replyingTo
        ? {
            senderName: replyingTo.senderName,
            text: replyingTo.text,
          }
        : null,
      reactions: [],
      pinned: false,
      delivered: true,
    };

    setConversations((prev) =>
      prev.map((c) =>
        c.id === targetConvId
          ? {
              ...c,
              lastTimestamp: timestamp,
              messages: [...c.messages, newMsg],
            }
          : c
      )
    );

    setDraft('');
    setReplyingTo(null);
    setAttachedMockFile(null);

    // Trigger natural typing indicator + reply from active contact
    setTimeout(() => {
      setConversations((prev) =>
        prev.map((c) =>
          c.id === targetConvId
            ? {
                ...c,
                isTyping: true,
                typingUser: c.type === 'channel' ? 'Marcus' : c.name.split(' ')[0],
              }
            : c
        )
      );
    }, 550);

    setTimeout(() => {
      setConversations((prev) =>
        prev.map((c) => {
          if (c.id !== targetConvId) return c;
          const replyPool = c.autoReplies || ['Got it—taking a look now.'];
          const replyText = replyPool[c.messages.length % replyPool.length];
          const responderName = c.type === 'channel' ? 'Marcus Vance' : c.name;
          const responderInitials =
            c.type === 'channel'
              ? 'MV'
              : c.avatarInitials || c.name.slice(0, 2).toUpperCase();

          const replyMsg = {
            id: `reply-${Date.now()}`,
            senderId: c.type === 'channel' ? 'marcus' : c.id,
            senderName: responderName,
            senderInitials: responderInitials,
            timestamp: formatNowTime(),
            dateGroup: 'Today, December 2',
            text: replyText,
            reactions: [],
            pinned: false,
          };

          return {
            ...c,
            isTyping: false,
            lastTimestamp: replyMsg.timestamp,
            unreadCount: activeConvId === targetConvId ? 0 : c.unreadCount + 1,
            messages: [...c.messages, replyMsg],
          };
        })
      );
    }, 2150);
  };

  // Composer key handling (Enter sends, Shift+Enter newline, Slash navigation)
  const handleComposerKeyDown = (e) => {
    if (matchingSlashCommands.length > 0) {
      if (e.key === 'ArrowDown') {
        e.preventDefault();
        setSlashIndex((prev) => (prev + 1) % matchingSlashCommands.length);
        return;
      }
      if (e.key === 'ArrowUp') {
        e.preventDefault();
        setSlashIndex(
          (prev) => (prev - 1 + matchingSlashCommands.length) % matchingSlashCommands.length
        );
        return;
      }
      if (e.key === 'Enter' || e.key === 'Tab') {
        e.preventDefault();
        const chosen = matchingSlashCommands[slashIndex] || matchingSlashCommands[0];
        setDraft(chosen.insertText);
        setSlashIndex(0);
        return;
      }
    }

    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      handleSendMessage();
    }
  };

  // Attach sample diagnostic file
  const handleMockAttach = () => {
    setAttachedMockFile({
      name: 'frame_timing_capture.json',
      size: '64 KB',
    });
    composerRef.current?.focus();
  };

  // Insert formatting markdown around selection
  const applyInlineFormat = (wrapper) => {
    const el = composerRef.current;
    if (!el) return;
    const start = el.selectionStart;
    const end = el.selectionEnd;
    const selected = draft.slice(start, end) || 'identifier';
    const next = draft.slice(0, start) + wrapper + selected + wrapper + draft.slice(end);
    setDraft(next);
    setTimeout(() => {
      el.focus();
      el.setSelectionRange(start + wrapper.length, start + wrapper.length + selected.length);
    }, 10);
  };

  // Filter messages in active thread if thread search is open
  const visibleMessages = useMemo(() => {
    if (!threadSearchOpen || !threadSearchQuery.trim()) return activeConv.messages;
    const q = threadSearchQuery.toLowerCase();
    return activeConv.messages.filter(
      (m) =>
        m.text.toLowerCase().includes(q) ||
        m.senderName.toLowerCase().includes(q) ||
        m.codeBlock?.code.toLowerCase().includes(q)
    );
  }, [activeConv.messages, threadSearchOpen, threadSearchQuery]);

  const pinnedMessages = useMemo(
    () => activeConv.messages.filter((m) => m.pinned),
    [activeConv.messages]
  );

  // Design Tokens mapped cleanly for Paper & Obsidian modes
  const tokens = isDark
    ? {
        canvasBg: '#111113',
        sidebarBg: '#151518',
        railBg: '#0E0E10',
        elevatedBg: '#18181B',
        hoverBg: '#1F1F23',
        activeItemBg: '#222226',
        border: '#27272A',
        subtleBorder: '#1F1F23',
        textPrimary: '#F4F4F5',
        textSecondary: '#A1A1AA',
        textMuted: '#71717A',
        accent: '#16A34A',
        accentSolid: '#15803D',
        accentTint: 'rgba(21, 128, 61, 0.16)',
        codeBg: '#0C0C0E',
        kbdBg: '#1E1E22',
      }
    : {
        canvasBg: '#F8F8F7',
        sidebarBg: '#F2F2F0',
        railBg: '#ECECE9',
        elevatedBg: '#FFFFFF',
        hoverBg: '#E9E9E6',
        activeItemBg: '#E4E4E0',
        border: '#E5E5E2',
        subtleBorder: '#EBEBE8',
        textPrimary: '#18181B',
        textSecondary: '#52525B',
        textMuted: '#71717A',
        accent: '#15803D',
        accentSolid: '#15803D',
        accentTint: 'rgba(21, 128, 61, 0.09)',
        codeBg: '#F2F2F0',
        kbdBg: '#E6E6E3',
      };

  const renderStatusDot = (status, size = 8) => {
    const color =
      status === 'online'
        ? '#15803D'
        : status === 'focus'
        ? '#B45309'
        : '#71717A';
    return (
      <span
        style={{
          width: `${size}px`,
          height: `${size}px`,
          backgroundColor: color,
          borderColor: tokens.sidebarBg,
        }}
        className="inline-block rounded-full border-[1.5px] shrink-0"
        title={status === 'online' ? 'Active' : status === 'focus' ? 'Focus mode' : 'Offline'}
      />
    );
  };

  return (
    <div
      style={{
        backgroundColor: tokens.canvasBg,
        color: tokens.textPrimary,
        fontFamily:
          "'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif",
      }}
      className="h-screen w-screen overflow-hidden flex select-none antialiased transition-colors duration-150"
    >
      {/* Font & Scrollbar Hairline Styling */}
      <style>{`
        @import url('https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600&family=JetBrains+Mono:wght@400;500&display=swap');
        .font-mono-tabular {
          font-family: 'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
          font-variant-numeric: tabular-nums;
        }
        .tabular-nums {
          font-variant-numeric: tabular-nums;
        }
        ::-webkit-scrollbar {
          width: 5px;
          height: 5px;
        }
        ::-webkit-scrollbar-track {
          background: transparent;
        }
        ::-webkit-scrollbar-thumb {
          background: ${isDark ? '#27272A' : '#DCDCD8'};
          border-radius: 3px;
        }
        ::-webkit-scrollbar-thumb:hover {
          background: ${isDark ? '#3F3F46' : '#C4C4BF'};
        }
        @keyframes pulseSubtle {
          0%, 100% { opacity: 0.35; }
          50% { opacity: 1; }
        }
        .typing-dot-1 { animation: pulseSubtle 1.2s infinite ease-in-out 0s; }
        .typing-dot-2 { animation: pulseSubtle 1.2s infinite ease-in-out 0.2s; }
        .typing-dot-3 { animation: pulseSubtle 1.2s infinite ease-in-out 0.4s; }
      `}</style>

      {/* =====================================================================
          1. LEFTMOST THIN WORKSPACE / ACCOUNT RAIL (56px wide)
      ====================================================================== */}
      <aside
        style={{
          width: '56px',
          backgroundColor: tokens.railBg,
          borderRight: `1px solid ${tokens.border}`,
        }}
        className="h-full shrink-0 flex flex-col items-center justify-between py-3 z-20"
      >
        {/* Top: Workspace Monogram Switcher */}
        <div className="flex flex-col items-center gap-2 w-full">
          {WORKSPACES.map((ws) => {
            const isActive = ws.id === activeWorkspaceId;
            return (
              <div key={ws.id} className="relative w-full flex justify-center">
                {isActive && (
                  <span
                    style={{ backgroundColor: tokens.accent }}
                    className="absolute left-0 top-1/2 -translate-y-1/2 w-[2.5px] h-5 rounded-r"
                  />
                )}
                <button
                  onClick={() => handleSelectWorkspace(ws.id)}
                  title={`${ws.name} — ${ws.role}`}
                  style={{
                    backgroundColor: isActive ? tokens.elevatedBg : 'transparent',
                    borderColor: isActive ? tokens.border : 'transparent',
                    color: isActive ? tokens.textPrimary : tokens.textMuted,
                  }}
                  className="w-9 h-9 rounded-[7px] border flex items-center justify-center text-[13px] font-semibold tracking-tight transition-colors duration-100 hover:opacity-90"
                >
                  {ws.monogram}
                </button>
              </div>
            );
          })}

          <div
            style={{ backgroundColor: tokens.border }}
            className="w-5 h-[1px] my-1"
          />

          {/* Quick Command Palette Trigger */}
          <button
            onClick={() => {
              setCommandPaletteOpen(true);
              setPaletteQuery('');
            }}
            title="Command Palette (⌘K)"
            style={{
              color: tokens.textMuted,
              borderColor: 'transparent',
            }}
            className="w-9 h-9 rounded-[7px] flex items-center justify-center transition-colors hover:bg-black/5 dark:hover:bg-white/5"
          >
            <Command className="w-[16px] h-[16px]" strokeWidth={1.75} />
          </button>
        </div>

        {/* Bottom: Theme Toggle ('Paper / Obsidian') & User Avatar */}
        <div className="flex flex-col items-center gap-2.5">
          <button
            onClick={() => setTheme(isDark ? 'paper' : 'obsidian')}
            title={`Switch to ${isDark ? 'Paper (Light)' : 'Obsidian (Dark)'} theme`}
            style={{
              backgroundColor: tokens.elevatedBg,
              borderColor: tokens.border,
              color: tokens.textSecondary,
            }}
            className="w-9 h-9 rounded-[7px] border flex items-center justify-center transition-colors"
          >
            {isDark ? (
              <Sun className="w-[15px] h-[15px]" strokeWidth={1.75} />
            ) : (
              <Moon className="w-[15px] h-[15px]" strokeWidth={1.75} />
            )}
          </button>

          {/* User Avatar with Status Switcher */}
          <button
            onClick={() => {
              const next = userStatus === 'online' ? 'focus' : 'online';
              setUserStatus(next);
              triggerToast(
                next === 'focus'
                  ? 'Status set to Focus (notifications quieted)'
                  : 'Status set to Active'
              );
            }}
            title="Arjun Kapoor (@arjun) · Click to toggle Focus status"
            className="relative w-9 h-9 rounded-[7px] flex items-center justify-center text-[11px] font-semibold tracking-tight border"
            style={{
              backgroundColor: isDark ? '#27272A' : '#18181B',
              borderColor: tokens.border,
              color: '#F4F4F5',
            }}
          >
            AK
            <span className="absolute -bottom-0.5 -right-0.5">
              {renderStatusDot(userStatus, 9)}
            </span>
          </button>
        </div>
      </aside>

      {/* =====================================================================
          2. CONVERSATION & THREAD SIDEBAR (280px wide)
      ====================================================================== */}
      <section
        style={{
          width: '280px',
          backgroundColor: tokens.sidebarBg,
          borderRight: `1px solid ${tokens.border}`,
        }}
        className="h-full shrink-0 flex flex-col"
      >
        {/* Workspace Title Header */}
        <div
          style={{ borderBottom: `1px solid ${tokens.border}` }}
          className="h-12 px-3.5 flex items-center justify-between shrink-0"
        >
          <div className="flex items-center gap-2 min-w-0">
            <span className="text-[13.5px] font-semibold tracking-[-0.01em] truncate">
              {WORKSPACES.find((w) => w.id === activeWorkspaceId)?.name}
            </span>
          </div>
          <span
            style={{
              color: tokens.textMuted,
              backgroundColor: tokens.kbdBg,
            }}
            className="font-mono-tabular text-[10px] px-1.5 py-0.5 rounded"
          >
            v2.4
          </span>
        </div>

        {/* Search Input with '/' shortcut hint */}
        <div className="px-3 pt-2.5 pb-2 shrink-0">
          <div
            style={{
              backgroundColor: tokens.elevatedBg,
              borderColor: tokens.border,
            }}
            className="h-8 px-2.5 rounded-[6px] border flex items-center gap-2 focus-within:border-[#15803D] transition-colors"
          >
            <Search
              className="w-3.5 h-3.5 shrink-0"
              style={{ color: tokens.textMuted }}
              strokeWidth={1.75}
            />
            <input
              ref={sidebarSearchRef}
              type="text"
              value={sidebarSearch}
              onChange={(e) => setSidebarSearch(e.target.value)}
              placeholder="Filter threads..."
              style={{ color: tokens.textPrimary }}
              className="bg-transparent text-[12.5px] w-full outline-none placeholder:text-[#71717A]"
            />
            {sidebarSearch ? (
              <button
                onClick={() => setSidebarSearch('')}
                style={{ color: tokens.textMuted }}
                className="hover:opacity-80"
              >
                <X className="w-3 h-3" />
              </button>
            ) : (
              <kbd
                style={{
                  backgroundColor: tokens.kbdBg,
                  color: tokens.textMuted,
                }}
                className="font-mono-tabular text-[10px] px-1.5 py-0.2 rounded shrink-0"
              >
                /
              </kbd>
            )}
          </div>

          {/* Segmented Filter Tabs */}
          <div
            style={{ borderBottom: `1px solid ${tokens.border}` }}
            className="flex items-center gap-3 mt-2.5 px-0.5"
          >
            {['All', 'Unread', 'Direct', 'Channels'].map((tab) => {
              const active = sidebarFilter === tab;
              return (
                <button
                  key={tab}
                  onClick={() => setSidebarFilter(tab)}
                  style={{
                    color: active ? tokens.textPrimary : tokens.textMuted,
                    borderBottomColor: active ? tokens.accent : 'transparent',
                  }}
                  className="pb-1.5 text-[11.5px] font-medium border-b-[1.5px] -mb-[1px] transition-colors"
                >
                  {tab}
                </button>
              );
            })}
          </div>
        </div>

        {/* Scrollable Conversation List */}
        <div className="flex-1 overflow-y-auto px-2 py-1 space-y-4">
          {/* Pinned Group */}
          {pinnedConversations.length > 0 && (
            <div>
              <div
                style={{ color: tokens.textMuted }}
                className="px-2 py-1 text-[10.5px] font-medium uppercase tracking-[0.06em]"
              >
                Pinned
              </div>
              <div className="space-y-0.5">
                {pinnedConversations.map((conv) => (
                  <ConversationRow
                    key={conv.id}
                    conv={conv}
                    isActive={conv.id === activeConv.id}
                    isMuted={!!mutedIds[conv.id]}
                    tokens={tokens}
                    isDark={isDark}
                    renderStatusDot={renderStatusDot}
                    onClick={() => selectConversation(conv.id)}
                  />
                ))}
              </div>
            </div>
          )}

          {/* Recent Group */}
          {recentConversations.length > 0 && (
            <div>
              <div
                style={{ color: tokens.textMuted }}
                className="px-2 py-1 text-[10.5px] font-medium uppercase tracking-[0.06em]"
              >
                Recent
              </div>
              <div className="space-y-0.5">
                {recentConversations.map((conv) => (
                  <ConversationRow
                    key={conv.id}
                    conv={conv}
                    isActive={conv.id === activeConv.id}
                    isMuted={!!mutedIds[conv.id]}
                    tokens={tokens}
                    isDark={isDark}
                    renderStatusDot={renderStatusDot}
                    onClick={() => selectConversation(conv.id)}
                  />
                ))}
              </div>
            </div>
          )}

          {filteredConversations.length === 0 && (
            <div
              style={{ color: tokens.textMuted }}
              className="px-3 py-8 text-center text-[12px]"
            >
              No matching conversations in this view.
            </div>
          )}
        </div>

        {/* Footer Sync Telemetry Line */}
        <div
          style={{
            borderTop: `1px solid ${tokens.border}`,
            color: tokens.textMuted,
          }}
          className="h-8 px-3.5 flex items-center justify-between text-[11px] shrink-0"
        >
          <span className="flex items-center gap-1.5">
            <span
              style={{ backgroundColor: tokens.accent }}
              className="w-1.5 h-1.5 rounded-full"
            />
            Local SQLite synced
          </span>
          <span className="font-mono-tabular text-[10.5px]">12ms RTT</span>
        </div>
      </section>

      {/* =====================================================================
          3. MAIN CONVERSATION CANVAS
      ====================================================================== */}
      <main
        style={{ backgroundColor: tokens.canvasBg }}
        className="flex-1 h-full min-w-0 flex flex-col relative"
      >
        {/* Solid Crisp Header */}
        <header
          style={{
            backgroundColor: tokens.canvasBg,
            borderBottom: `1px solid ${tokens.border}`,
          }}
          className="h-12 px-5 flex items-center justify-between shrink-0 z-10"
        >
          <div className="flex items-center gap-2.5 min-w-0">
            {activeConv.type === 'channel' ? (
              <Hash
                className="w-4 h-4 shrink-0"
                style={{ color: tokens.textMuted }}
                strokeWidth={1.75}
              />
            ) : (
              renderStatusDot(activeConv.status, 8)
            )}

            <h1 className="text-[13.5px] font-semibold tracking-[-0.01em] truncate">
              {activeConv.name}
            </h1>

            <span
              style={{ backgroundColor: tokens.border }}
              className="w-[1px] h-3.5 shrink-0"
            />

            <p
              style={{ color: tokens.textMuted }}
              className="text-[12px] truncate hidden sm:block"
            >
              {activeConv.type === 'channel' ? activeConv.topic : activeConv.role}
            </p>
          </div>

          {/* Right Header Controls */}
          <div className="flex items-center gap-1.5 shrink-0">
            {/* Subtle E2E / Latency Pill */}
            <div
              style={{
                borderColor: tokens.border,
                color: tokens.textMuted,
              }}
              className="hidden md:flex items-center gap-1.5 px-2 py-1 rounded-[5px] border text-[11px]"
              title="End-to-end encrypted via MLS key schedule"
            >
              <Lock className="w-3 h-3" strokeWidth={1.75} />
              <span className="font-mono-tabular">E2E</span>
            </div>

            {/* Search in Thread Toggle */}
            <button
              onClick={() => {
                setThreadSearchOpen((prev) => !prev);
                setThreadSearchQuery('');
              }}
              title="Search inside conversation"
              style={{
                backgroundColor: threadSearchOpen ? tokens.activeItemBg : 'transparent',
                color: threadSearchOpen ? tokens.textPrimary : tokens.textSecondary,
              }}
              className="w-8 h-8 rounded-[6px] flex items-center justify-center transition-colors hover:opacity-80"
            >
              <Search className="w-[15px] h-[15px]" strokeWidth={1.75} />
            </button>

            {/* Right Context Drawer Toggle (⌘I) */}
            <button
              onClick={() => setRightDrawerOpen((prev) => !prev)}
              title="Toggle Details Drawer (⌘I)"
              style={{
                backgroundColor: rightDrawerOpen ? tokens.activeItemBg : 'transparent',
                color: rightDrawerOpen ? tokens.textPrimary : tokens.textSecondary,
              }}
              className="w-8 h-8 rounded-[6px] flex items-center justify-center transition-colors hover:opacity-80"
            >
              <PanelRight className="w-[15px] h-[15px]" strokeWidth={1.75} />
            </button>
          </div>
        </header>

        {/* Optional In-Thread Search Bar */}
        {threadSearchOpen && (
          <div
            style={{
              backgroundColor: tokens.sidebarBg,
              borderBottom: `1px solid ${tokens.border}`,
            }}
            className="px-5 py-2 flex items-center justify-between gap-3 shrink-0"
          >
            <div className="flex items-center gap-2 flex-1">
              <Search
                className="w-3.5 h-3.5"
                style={{ color: tokens.textMuted }}
                strokeWidth={1.75}
              />
              <input
                type="text"
                autoFocus
                value={threadSearchQuery}
                onChange={(e) => setThreadSearchQuery(e.target.value)}
                placeholder={`Search messages in ${activeConv.name}...`}
                className="bg-transparent text-[12.5px] w-full outline-none"
              />
            </div>
            <span
              style={{ color: tokens.textMuted }}
              className="font-mono-tabular text-[11px]"
            >
              {visibleMessages.length} match{visibleMessages.length === 1 ? '' : 'es'}
            </span>
            <button
              onClick={() => {
                setThreadSearchOpen(false);
                setThreadSearchQuery('');
              }}
              style={{ color: tokens.textMuted }}
            >
              <X className="w-3.5 h-3.5" />
            </button>
          </div>
        )}

        {/* Message Stream */}
        <div className="flex-1 overflow-y-auto px-5 py-4 select-text">
          <div className="max-w-[780px] mx-auto">
            {visibleMessages.map((msg, idx) => {
              const prevMsg = visibleMessages[idx - 1];
              const showDateDivider = !prevMsg || prevMsg.dateGroup !== msg.dateGroup;
              const isGroupedWithPrev =
                !showDateDivider &&
                prevMsg &&
                prevMsg.senderId === msg.senderId &&
                !msg.quote;

              return (
                <React.Fragment key={msg.id}>
                  {/* Date Divider */}
                  {showDateDivider && (
                    <div className="flex items-center gap-3 my-5">
                      <div
                        style={{ backgroundColor: tokens.border }}
                        className="h-[1px] flex-1"
                      />
                      <span
                        style={{
                          color: tokens.textMuted,
                          borderColor: tokens.border,
                          backgroundColor: tokens.canvasBg,
                        }}
                        className="font-mono-tabular text-[11px] px-2.5 py-0.5 rounded-[5px] border"
                      >
                        {msg.dateGroup}
                      </span>
                      <div
                        style={{ backgroundColor: tokens.border }}
                        className="h-[1px] flex-1"
                      />
                    </div>
                  )}

                  {/* Message Row */}
                  <MessageItem
                    msg={msg}
                    isGrouped={isGroupedWithPrev}
                    tokens={tokens}
                    isDark={isDark}
                    copiedId={copiedId}
                    onCopy={handleCopyText}
                    onReply={() => {
                      setReplyingTo(msg);
                      composerRef.current?.focus();
                    }}
                    onToggleReaction={(emoji) => handleToggleReaction(msg.id, emoji)}
                    onTogglePin={() => handleTogglePin(msg.id)}
                    onPreviewAttachment={(att) => setPreviewFile(att)}
                  />
                </React.Fragment>
              );
            })}

            {/* Live Typing Indicator */}
            {activeConv.isTyping && (
              <div className="flex items-center gap-2.5 mt-3 pl-10">
                <div
                  style={{
                    backgroundColor: tokens.sidebarBg,
                    borderColor: tokens.border,
                  }}
                  className="px-2.5 py-1.5 rounded-[6px] border flex items-center gap-1.5"
                >
                  <span
                    style={{ backgroundColor: tokens.textMuted }}
                    className="w-1.5 h-1.5 rounded-full typing-dot-1"
                  />
                  <span
                    style={{ backgroundColor: tokens.textMuted }}
                    className="w-1.5 h-1.5 rounded-full typing-dot-2"
                  />
                  <span
                    style={{ backgroundColor: tokens.textMuted }}
                    className="w-1.5 h-1.5 rounded-full typing-dot-3"
                  />
                </div>
                <span
                  style={{ color: tokens.textMuted }}
                  className="text-[11.5px]"
                >
                  {activeConv.typingUser || activeConv.name} is typing...
                </span>
              </div>
            )}

            <div ref={messagesEndRef} className="h-2" />
          </div>
        </div>

        {/* Interactive Message Composer */}
        <div className="px-5 pb-4 pt-1 shrink-0">
          <div className="max-w-[780px] mx-auto relative">
            {/* Slash Command Popup */}
            {matchingSlashCommands.length > 0 && (
              <div
                style={{
                  backgroundColor: tokens.elevatedBg,
                  borderColor: tokens.border,
                }}
                className="absolute bottom-full left-0 mb-2 w-80 rounded-[8px] border overflow-hidden z-30"
              >
                <div
                  style={{
                    borderBottom: `1px solid ${tokens.border}`,
                    color: tokens.textMuted,
                  }}
                  className="px-3 py-1.5 text-[10.5px] font-medium uppercase tracking-wider flex items-center justify-between"
                >
                  <span>Commands</span>
                  <span className="font-mono-tabular">↵ to insert</span>
                </div>
                <div className="p-1">
                  {matchingSlashCommands.map((item, i) => (
                    <button
                      key={item.cmd}
                      onClick={() => {
                        setDraft(item.insertText);
                        composerRef.current?.focus();
                      }}
                      style={{
                        backgroundColor:
                          i === slashIndex ? tokens.activeItemBg : 'transparent',
                      }}
                      className="w-full text-left px-2.5 py-2 rounded-[5px] flex items-start justify-between gap-2 transition-colors"
                    >
                      <div>
                        <div className="flex items-center gap-2">
                          <span
                            style={{ color: tokens.accent }}
                            className="font-mono-tabular text-[12px] font-medium"
                          >
                            {item.cmd}
                          </span>
                          <span className="text-[12px] font-medium">
                            {item.label}
                          </span>
                        </div>
                        <p
                          style={{ color: tokens.textMuted }}
                          className="text-[11px] mt-0.5"
                        >
                          {item.desc}
                        </p>
                      </div>
                    </button>
                  ))}
                </div>
              </div>
            )}

            {/* Composer Box */}
            <div
              style={{
                backgroundColor: tokens.elevatedBg,
                borderColor: tokens.border,
              }}
              className="rounded-[8px] border transition-colors focus-within:border-[#15803D]"
            >
              {/* Quoted Reply Banner */}
              {replyingTo && (
                <div
                  style={{
                    backgroundColor: tokens.sidebarBg,
                    borderBottom: `1px solid ${tokens.border}`,
                  }}
                  className="px-3 py-1.5 rounded-t-[7px] flex items-center justify-between gap-2 text-[12px]"
                >
                  <div className="flex items-center gap-2 min-w-0">
                    <Reply
                      className="w-3.5 h-3.5 shrink-0"
                      style={{ color: tokens.accent }}
                    />
                    <span style={{ color: tokens.textMuted }}>Replying to</span>
                    <span className="font-medium shrink-0">
                      {replyingTo.senderName}:
                    </span>
                    <span
                      style={{ color: tokens.textSecondary }}
                      className="truncate"
                    >
                      {replyingTo.text}
                    </span>
                  </div>
                  <button
                    onClick={() => setReplyingTo(null)}
                    style={{ color: tokens.textMuted }}
                  >
                    <X className="w-3.5 h-3.5" />
                  </button>
                </div>
              )}

              {/* Staged Attachment Chip */}
              {attachedMockFile && (
                <div
                  style={{
                    borderBottom: `1px solid ${tokens.border}`,
                  }}
                  className="px-3 py-2 flex items-center justify-between"
                >
                  <div
                    style={{
                      backgroundColor: tokens.sidebarBg,
                      borderColor: tokens.border,
                    }}
                    className="inline-flex items-center gap-2 px-2.5 py-1 rounded-[5px] border text-[12px]"
                  >
                    <FileText
                      className="w-3.5 h-3.5"
                      style={{ color: tokens.accent }}
                    />
                    <span className="font-mono-tabular text-[11.5px]">
                      {attachedMockFile.name}
                    </span>
                    <span
                      style={{ color: tokens.textMuted }}
                      className="font-mono-tabular text-[11px]"
                    >
                      · {attachedMockFile.size}
                    </span>
                    <button
                      onClick={() => setAttachedMockFile(null)}
                      style={{ color: tokens.textMuted }}
                      className="ml-1 hover:opacity-80"
                    >
                      <X className="w-3 h-3" />
                    </button>
                  </div>
                </div>
              )}

              {/* Optional Formatting Bar */}
              {showFormattingBar && (
                <div
                  style={{
                    borderBottom: `1px solid ${tokens.subtleBorder}`,
                    color: tokens.textSecondary,
                  }}
                  className="px-3 py-1.5 flex items-center gap-1.5 text-[11.5px]"
                >
                  <button
                    onClick={() => applyInlineFormat('**')}
                    className="px-2 py-0.5 rounded hover:bg-black/5 dark:hover:bg-white/5 font-semibold"
                  >
                    Bold
                  </button>
                  <button
                    onClick={() => applyInlineFormat('_')}
                    className="px-2 py-0.5 rounded hover:bg-black/5 dark:hover:bg-white/5 italic"
                  >
                    Italic
                  </button>
                  <button
                    onClick={() => applyInlineFormat('`')}
                    className="px-2 py-0.5 rounded hover:bg-black/5 dark:hover:bg-white/5 font-mono-tabular"
                  >
                    Code
                  </button>
                  <button
                    onClick={() =>
                      setDraft((d) =>
                        d ? `${d}\n\`\`\`ts\n\n\`\`\`` : '```ts\n\n```'
                      )
                    }
                    className="px-2 py-0.5 rounded hover:bg-black/5 dark:hover:bg-white/5 font-mono-tabular"
                  >
                    Block
                  </button>
                </div>
              )}

              {/* Textarea */}
              <div className="px-3.5 pt-2.5 pb-1.5">
                <textarea
                  ref={composerRef}
                  rows={1}
                  value={draft}
                  onChange={(e) => {
                    setDraft(e.target.value);
                    setSlashIndex(0);
                  }}
                  onKeyDown={handleComposerKeyDown}
                  placeholder={`Message ${
                    activeConv.type === 'channel'
                      ? `#${activeConv.name}`
                      : activeConv.name
                  } · Type / for commands`}
                  style={{ color: tokens.textPrimary }}
                  className="w-full bg-transparent text-[13.5px] leading-[1.48] resize-none outline-none placeholder:text-[#71717A]"
                />
              </div>

              {/* Bottom Action Strip */}
              <div className="px-2.5 pb-2 pt-1 flex items-center justify-between">
                <div className="flex items-center gap-1">
                  <button
                    onClick={handleMockAttach}
                    title="Attach diagnostic trace or file"
                    style={{ color: tokens.textMuted }}
                    className="w-7 h-7 rounded-[5px] flex items-center justify-center hover:bg-black/5 dark:hover:bg-white/5 transition-colors"
                  >
                    <Paperclip className="w-[15px] h-[15px]" strokeWidth={1.75} />
                  </button>
                  <button
                    onClick={() => setShowFormattingBar((prev) => !prev)}
                    title="Toggle inline formatting"
                    style={{
                      color: showFormattingBar ? tokens.accent : tokens.textMuted,
                      backgroundColor: showFormattingBar
                        ? tokens.accentTint
                        : 'transparent',
                    }}
                    className="w-7 h-7 rounded-[5px] flex items-center justify-center hover:bg-black/5 dark:hover:bg-white/5 transition-colors"
                  >
                    <Code className="w-[15px] h-[15px]" strokeWidth={1.75} />
                  </button>
                  <button
                    onClick={() => {
                      setDraft('/');
                      composerRef.current?.focus();
                    }}
                    title="Slash commands"
                    style={{ color: tokens.textMuted }}
                    className="px-2 h-7 rounded-[5px] flex items-center gap-1 text-[11.5px] font-mono-tabular hover:bg-black/5 dark:hover:bg-white/5 transition-colors"
                  >
                    <span>/</span>
                    <span className="hidden sm:inline font-sans">Commands</span>
                  </button>
                </div>

                <div className="flex items-center gap-2.5">
                  <span
                    style={{ color: tokens.textMuted }}
                    className="hidden sm:inline text-[11px]"
                  >
                    <kbd className="font-mono-tabular">↵</kbd> send ·{' '}
                    <kbd className="font-mono-tabular">⇧↵</kbd> newline
                  </span>

                  <button
                    onClick={handleSendMessage}
                    disabled={!draft.trim() && !attachedMockFile}
                    style={{
                      backgroundColor:
                        draft.trim() || attachedMockFile
                          ? tokens.accentSolid
                          : tokens.kbdBg,
                      color:
                        draft.trim() || attachedMockFile
                          ? '#FFFFFF'
                          : tokens.textMuted,
                    }}
                    className="h-7 px-3 rounded-[6px] text-[12px] font-medium flex items-center gap-1.5 transition-colors disabled:cursor-not-allowed"
                  >
                    <span>Send</span>
                    <ArrowUp className="w-3.5 h-3.5" strokeWidth={2} />
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>
      </main>

      {/* =====================================================================
          4. COLLAPSIBLE RIGHT CONTEXT DRAWER (260px wide)
      ====================================================================== */}
      {rightDrawerOpen && (
        <aside
          style={{
            width: '260px',
            backgroundColor: tokens.sidebarBg,
            borderLeft: `1px solid ${tokens.border}`,
          }}
          className="h-full shrink-0 flex flex-col overflow-y-auto"
        >
          {/* Drawer Header */}
          <div
            style={{ borderBottom: `1px solid ${tokens.border}` }}
            className="h-12 px-4 flex items-center justify-between shrink-0"
          >
            <span className="text-[12.5px] font-semibold tracking-[-0.01em]">
              {activeConv.type === 'channel' ? 'Channel Details' : 'Profile'}
            </span>
            <button
              onClick={() => setRightDrawerOpen(false)}
              style={{ color: tokens.textMuted }}
              className="w-6 h-6 rounded flex items-center justify-center hover:opacity-80"
            >
              <X className="w-3.5 h-3.5" />
            </button>
          </div>

          {/* Identity Block */}
          <div
            style={{ borderBottom: `1px solid ${tokens.border}` }}
            className="p-4"
          >
            <div className="flex items-center gap-3">
              <div
                style={{
                  backgroundColor: isDark ? '#27272A' : '#18181B',
                  color: '#F4F4F5',
                }}
                className="w-10 h-10 rounded-[7px] flex items-center justify-center text-[13px] font-semibold shrink-0"
              >
                {activeConv.type === 'channel'
                  ? '#'
                  : activeConv.avatarInitials}
              </div>
              <div className="min-w-0">
                <div className="text-[13.5px] font-semibold truncate">
                  {activeConv.name}
                </div>
                <div
                  style={{ color: tokens.textMuted }}
                  className="font-mono-tabular text-[11.5px] truncate"
                >
                  {activeConv.type === 'channel'
                    ? `${activeConv.memberCount} members`
                    : activeConv.handle}
                </div>
              </div>
            </div>

            <p
              style={{ color: tokens.textSecondary }}
              className="text-[12px] leading-[1.45] mt-3"
            >
              {activeConv.type === 'channel'
                ? activeConv.topic
                : activeConv.role}
            </p>

            {activeConv.statusNote && (
              <div
                style={{
                  backgroundColor: tokens.elevatedBg,
                  borderColor: tokens.border,
                  color: tokens.textSecondary,
                }}
                className="mt-3 px-2.5 py-1.5 rounded-[6px] border flex items-center gap-2 text-[11.5px]"
              >
                {renderStatusDot(activeConv.status, 7)}
                <span className="truncate">{activeConv.statusNote}</span>
              </div>
            )}
          </div>

          {/* Notification Mute Toggle */}
          <div
            style={{ borderBottom: `1px solid ${tokens.border}` }}
            className="px-4 py-3 flex items-center justify-between"
          >
            <div className="flex items-center gap-2 text-[12.5px]">
              {mutedIds[activeConv.id] ? (
                <BellOff
                  className="w-3.5 h-3.5"
                  style={{ color: tokens.textMuted }}
                />
              ) : (
                <Bell
                  className="w-3.5 h-3.5"
                  style={{ color: tokens.textSecondary }}
                />
              )}
              <span>Notifications</span>
            </div>
            <button
              onClick={() => {
                const next = !mutedIds[activeConv.id];
                setMutedIds((prev) => ({ ...prev, [activeConv.id]: next }));
                triggerToast(
                  next ? `Muted ${activeConv.name}` : `Unmuted ${activeConv.name}`
                );
              }}
              style={{
                backgroundColor: mutedIds[activeConv.id]
                  ? tokens.kbdBg
                  : tokens.accentSolid,
                color: mutedIds[activeConv.id] ? tokens.textSecondary : '#FFFFFF',
              }}
              className="px-2 py-0.5 rounded-[5px] text-[11px] font-medium transition-colors"
            >
              {mutedIds[activeConv.id] ? 'Muted' : 'Active'}
            </button>
          </div>

          {/* Pinned Messages Section */}
          <div
            style={{ borderBottom: `1px solid ${tokens.border}` }}
            className="p-4"
          >
            <div className="flex items-center justify-between mb-2.5">
              <span
                style={{ color: tokens.textMuted }}
                className="text-[10.5px] font-medium uppercase tracking-[0.06em]"
              >
                Pinned ({pinnedMessages.length})
              </span>
              <Pin className="w-3 h-3" style={{ color: tokens.textMuted }} />
            </div>

            {pinnedMessages.length === 0 ? (
              <p
                style={{ color: tokens.textMuted }}
                className="text-[11.5px]"
              >
                No pinned messages yet.
              </p>
            ) : (
              <div className="space-y-2">
                {pinnedMessages.map((pm) => (
                  <div
                    key={pm.id}
                    style={{
                      backgroundColor: tokens.elevatedBg,
                      borderColor: tokens.border,
                    }}
                    className="p-2.5 rounded-[6px] border text-[11.5px]"
                  >
                    <div className="flex items-center justify-between mb-1">
                      <span className="font-medium">{pm.senderName}</span>
                      <span
                        style={{ color: tokens.textMuted }}
                        className="font-mono-tabular text-[10px]"
                      >
                        {pm.timestamp}
                      </span>
                    </div>
                    <p
                      style={{ color: tokens.textSecondary }}
                      className="line-clamp-2 leading-[1.4]"
                    >
                      {pm.text}
                    </p>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Shared Files & Traces */}
          <div className="p-4">
            <div className="flex items-center justify-between mb-2.5">
              <span
                style={{ color: tokens.textMuted }}
                className="text-[10.5px] font-medium uppercase tracking-[0.06em]"
              >
                Shared Artifacts ({activeConv.sharedFiles?.length || 0})
              </span>
            </div>

            {!activeConv.sharedFiles || activeConv.sharedFiles.length === 0 ? (
              <p
                style={{ color: tokens.textMuted }}
                className="text-[11.5px]"
              >
                No shared traces or files.
              </p>
            ) : (
              <div className="space-y-1.5">
                {activeConv.sharedFiles.map((file) => (
                  <button
                    key={file.id}
                    onClick={() =>
                      setPreviewFile({
                        name: file.name,
                        size: file.size,
                        meta: `Shared ${file.date}`,
                        previewLines: [
                          `// Artifact: ${file.name}`,
                          `// Size: ${file.size} · Verified SHA-256`,
                          '{"trace_version": 2, "sampling_hz": 1000, "status": "clean"}'
                        ],
                      })
                    }
                    style={{
                      backgroundColor: tokens.elevatedBg,
                      borderColor: tokens.border,
                    }}
                    className="w-full text-left p-2 rounded-[6px] border flex items-center justify-between gap-2 hover:border-[#15803D] transition-colors"
                  >
                    <div className="min-w-0">
                      <div className="font-mono-tabular text-[11.5px] truncate">
                        {file.name}
                      </div>
                      <div
                        style={{ color: tokens.textMuted }}
                        className="font-mono-tabular text-[10px] mt-0.5"
                      >
                        {file.size} · {file.date}
                      </div>
                    </div>
                    <Eye
                      className="w-3.5 h-3.5 shrink-0"
                      style={{ color: tokens.textMuted }}
                    />
                  </button>
                ))}
              </div>
            )}
          </div>
        </aside>
      )}

      {/* =====================================================================
          5. COMMAND PALETTE MODAL (⌘K)
      ====================================================================== */}
      {commandPaletteOpen && (
        <div
          onClick={() => setCommandPaletteOpen(false)}
          className="fixed inset-0 bg-black/40 z-50 flex items-start justify-center pt-[14vh] px-4"
        >
          <div
            onClick={(e) => e.stopPropagation()}
            style={{
              backgroundColor: tokens.elevatedBg,
              borderColor: tokens.border,
            }}
            className="w-full max-w-[520px] rounded-[9px] border overflow-hidden"
          >
            {/* Input Row */}
            <div
              style={{ borderBottom: `1px solid ${tokens.border}` }}
              className="h-11 px-3.5 flex items-center gap-2.5"
            >
              <Command
                className="w-4 h-4 shrink-0"
                style={{ color: tokens.textMuted }}
              />
              <input
                ref={paletteInputRef}
                type="text"
                value={paletteQuery}
                onChange={(e) => setPaletteQuery(e.target.value)}
                placeholder="Jump to thread, toggle theme, or filter unread..."
                className="w-full bg-transparent text-[13.5px] outline-none"
              />
              <kbd
                style={{
                  backgroundColor: tokens.kbdBg,
                  color: tokens.textMuted,
                }}
                className="font-mono-tabular text-[10px] px-1.5 py-0.5 rounded"
              >
                ESC
              </kbd>
            </div>

            {/* Actions & Threads */}
            <div className="max-h-80 overflow-y-auto p-1.5 space-y-2">
              <div>
                <div
                  style={{ color: tokens.textMuted }}
                  className="px-2.5 py-1 text-[10.5px] font-medium uppercase tracking-wider"
                >
                  Quick Actions
                </div>
                <button
                  onClick={() => {
                    setTheme(isDark ? 'paper' : 'obsidian');
                    setCommandPaletteOpen(false);
                  }}
                  className="w-full px-2.5 py-2 rounded-[6px] flex items-center justify-between text-[12.5px] hover:bg-black/5 dark:hover:bg-white/5"
                >
                  <span className="flex items-center gap-2.5">
                    {isDark ? (
                      <Sun className="w-4 h-4" />
                    ) : (
                      <Moon className="w-4 h-4" />
                    )}
                    <span>
                      Switch to {isDark ? 'Paper (Light)' : 'Obsidian (Dark)'} Theme
                    </span>
                  </span>
                  <span
                    style={{ color: tokens.textMuted }}
                    className="font-mono-tabular text-[11px]"
                  >
                    Theme
                  </span>
                </button>

                <button
                  onClick={() => {
                    setSidebarFilter('Unread');
                    const firstUnread = conversations.find((c) => c.unreadCount > 0);
                    if (firstUnread) {
                      setActiveWorkspaceId(firstUnread.workspaceId);
                      selectConversation(firstUnread.id);
                    }
                    setCommandPaletteOpen(false);
                  }}
                  className="w-full px-2.5 py-2 rounded-[6px] flex items-center justify-between text-[12.5px] hover:bg-black/5 dark:hover:bg-white/5"
                >
                  <span className="flex items-center gap-2.5">
                    <Sparkles
                      className="w-4 h-4"
                      style={{ color: tokens.accent }}
                    />
                    <span>Jump to next unread conversation</span>
                  </span>
                  <span
                    style={{ color: tokens.textMuted }}
                    className="font-mono-tabular text-[11px]"
                  >
                    Unread
                  </span>
                </button>
              </div>

              <div>
                <div
                  style={{ color: tokens.textMuted }}
                  className="px-2.5 py-1 text-[10.5px] font-medium uppercase tracking-wider"
                >
                  Conversations
                </div>
                {conversations
                  .filter((c) =>
                    c.name.toLowerCase().includes(paletteQuery.toLowerCase())
                  )
                  .map((c) => (
                    <button
                      key={c.id}
                      onClick={() => {
                        setActiveWorkspaceId(c.workspaceId);
                        selectConversation(c.id);
                        setCommandPaletteOpen(false);
                      }}
                      className="w-full px-2.5 py-2 rounded-[6px] flex items-center justify-between text-[12.5px] hover:bg-black/5 dark:hover:bg-white/5"
                    >
                      <span className="flex items-center gap-2.5">
                        {c.type === 'channel' ? (
                          <Hash
                            className="w-3.5 h-3.5"
                            style={{ color: tokens.textMuted }}
                          />
                        ) : (
                          renderStatusDot(c.status, 7)
                        )}
                        <span className="font-medium">{c.name}</span>
                        <span
                          style={{ color: tokens.textMuted }}
                          className="text-[11px]"
                        >
                          · {WORKSPACES.find((w) => w.id === c.workspaceId)?.name}
                        </span>
                      </span>
                      <span
                        style={{ color: tokens.textMuted }}
                        className="font-mono-tabular text-[11px]"
                      >
                        {c.lastTimestamp}
                      </span>
                    </button>
                  ))}
              </div>
            </div>
          </div>
        </div>
      )}

      {/* =====================================================================
          6. INLINE ATTACHMENT PREVIEW MODAL
      ====================================================================== */}
      {previewFile && (
        <div
          onClick={() => setPreviewFile(null)}
          className="fixed inset-0 bg-black/40 z-50 flex items-center justify-center p-4"
        >
          <div
            onClick={(e) => e.stopPropagation()}
            style={{
              backgroundColor: tokens.elevatedBg,
              borderColor: tokens.border,
            }}
            className="w-full max-w-[540px] rounded-[8px] border overflow-hidden"
          >
            <div
              style={{ borderBottom: `1px solid ${tokens.border}` }}
              className="h-11 px-4 flex items-center justify-between"
            >
              <div className="flex items-center gap-2">
                <FileText
                  className="w-4 h-4"
                  style={{ color: tokens.accent }}
                />
                <span className="font-mono-tabular text-[12.5px] font-medium">
                  {previewFile.name}
                </span>
                <span
                  style={{ color: tokens.textMuted }}
                  className="font-mono-tabular text-[11px]"
                >
                  ({previewFile.size})
                </span>
              </div>
              <button
                onClick={() => setPreviewFile(null)}
                style={{ color: tokens.textMuted }}
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <div
              style={{ backgroundColor: tokens.codeBg }}
              className="p-4 font-mono-tabular text-[12px] leading-[1.6] overflow-x-auto"
            >
              {(previewFile.previewLines || []).map((line, i) => (
                <div key={i} className="whitespace-pre">
                  {line}
                </div>
              ))}
            </div>
            <div
              style={{ borderTop: `1px solid ${tokens.border}` }}
              className="px-4 py-2.5 flex items-center justify-between text-[11.5px]"
            >
              <span style={{ color: tokens.textMuted }}>
                {previewFile.meta}
              </span>
              <button
                onClick={() => {
                  triggerToast(`Downloaded ${previewFile.name}`);
                  setPreviewFile(null);
                }}
                style={{
                  backgroundColor: tokens.accentSolid,
                  color: '#FFFFFF',
                }}
                className="px-3 py-1 rounded-[5px] font-medium flex items-center gap-1.5"
              >
                <Download className="w-3.5 h-3.5" />
                <span>Download</span>
              </button>
            </div>
          </div>
        </div>
      )}

      {/* =====================================================================
          7. SUBTLE MINIMAL TOAST FEEDBACK
      ====================================================================== */}
      {toastMessage && (
        <div
          style={{
            backgroundColor: tokens.elevatedBg,
            borderColor: tokens.border,
            color: tokens.textPrimary,
          }}
          className="fixed bottom-4 right-4 z-50 px-3 py-1.5 rounded-[6px] border text-[12px] flex items-center gap-2"
        >
          <span
            style={{ backgroundColor: tokens.accent }}
            className="w-1.5 h-1.5 rounded-full"
          />
          <span>{toastMessage}</span>
        </div>
      )}
    </div>
  );
}

/* ============================================================================
   SUBCOMPONENT: CONVERSATION SIDEBAR ROW
============================================================================ */
function ConversationRow({
  conv,
  isActive,
  isMuted,
  tokens,
  isDark,
  renderStatusDot,
  onClick,
}) {
  const lastMsg = conv.messages[conv.messages.length - 1];
  const previewText = conv.isTyping
    ? `${conv.typingUser || conv.name} is typing...`
    : lastMsg?.text || 'No messages yet';

  return (
    <button
      onClick={onClick}
      style={{
        backgroundColor: isActive ? tokens.activeItemBg : 'transparent',
      }}
      className="w-full text-left px-2.5 py-2 rounded-[6px] flex items-start gap-2.5 transition-colors hover:opacity-95 group"
    >
      {/* Left Icon / Avatar */}
      <div className="mt-0.5 shrink-0">
        {conv.type === 'channel' ? (
          <div
            style={{
              backgroundColor: tokens.elevatedBg,
              borderColor: tokens.border,
              color: isActive ? tokens.textPrimary : tokens.textMuted,
            }}
            className="w-6 h-6 rounded-[5px] border flex items-center justify-center"
          >
            <Hash className="w-3.5 h-3.5" strokeWidth={1.75} />
          </div>
        ) : (
          <div className="relative">
            <div
              style={{
                backgroundColor: isDark ? '#27272A' : '#18181B',
                color: '#F4F4F5',
              }}
              className="w-6 h-6 rounded-[5px] flex items-center justify-center text-[10px] font-semibold"
            >
              {conv.avatarInitials}
            </div>
            <span className="absolute -bottom-0.5 -right-0.5">
              {renderStatusDot(conv.status, 7)}
            </span>
          </div>
        )}
      </div>

      {/* Middle Title & Snippet */}
      <div className="flex-1 min-w-0">
        <div className="flex items-center justify-between gap-1.5">
          <span
            style={{
              color:
                conv.unreadCount > 0 || isActive
                  ? tokens.textPrimary
                  : tokens.textSecondary,
            }}
            className={`text-[12.5px] truncate ${
              conv.unreadCount > 0 || isActive ? 'font-semibold' : 'font-medium'
            }`}
          >
            {conv.name}
          </span>
          <span
            style={{ color: tokens.textMuted }}
            className="font-mono-tabular text-[10.5px] shrink-0"
          >
            {conv.lastTimestamp}
          </span>
        </div>

        <div className="flex items-center justify-between gap-1.5 mt-0.5">
          <p
            style={{
              color: conv.isTyping ? tokens.accent : tokens.textMuted,
            }}
            className="text-[11.5px] truncate"
          >
            {previewText}
          </p>

          {conv.unreadCount > 0 && !isMuted && (
            <span
              style={{
                backgroundColor: tokens.accentSolid,
                color: '#FFFFFF',
              }}
              className="font-mono-tabular text-[10px] font-medium px-1.5 min-w-[17px] h-[16px] rounded-[4px] flex items-center justify-center shrink-0"
            >
              {conv.unreadCount}
            </span>
          )}
        </div>
      </div>
    </button>
  );
}

/* ============================================================================
   SUBCOMPONENT: MESSAGE STREAM ITEM (Grouped & Interactive)
============================================================================ */
function MessageItem({
  msg,
  isGrouped,
  tokens,
  isDark,
  copiedId,
  onCopy,
  onReply,
  onToggleReaction,
  onTogglePin,
  onPreviewAttachment,
}) {
  const [hovered, setHovered] = useState(false);

  // Format inline backticks (`code`) cleanly
  const renderFormattedText = (text) => {
    const parts = text.split(/(`[^`]+`)/g);
    return parts.map((part, idx) => {
      if (part.startsWith('`') && part.endsWith('`') && part.length > 2) {
        return (
          <code
            key={idx}
            style={{
              backgroundColor: tokens.codeBg,
              borderColor: tokens.border,
              color: tokens.textPrimary,
            }}
            className="font-mono-tabular text-[12px] px-1.5 py-0.5 rounded-[4px] border mx-0.5"
          >
            {part.slice(1, -1)}
          </code>
        );
      }
      return <span key={idx}>{part}</span>;
    });
  };

  return (
    <div
      onMouseEnter={() => setHovered(true)}
      onMouseLeave={() => setHovered(false)}
      style={{
        backgroundColor: hovered
          ? isDark
            ? 'rgba(255,255,255,0.02)'
            : 'rgba(0,0,0,0.018)'
          : 'transparent',
      }}
      className={`group relative rounded-[6px] px-2 -mx-2 transition-colors ${
        isGrouped ? 'py-[3px]' : 'pt-3 pb-[3px]'
      }`}
    >
      {/* Hover Action Bar (Restrained Hairline Toolbar) */}
      {hovered && (
        <div
          style={{
            backgroundColor: tokens.elevatedBg,
            borderColor: tokens.border,
          }}
          className="absolute -top-3.5 right-2 z-10 rounded-[6px] border px-1 py-0.5 flex items-center gap-0.5"
        >
          {QUICK_REACTIONS.slice(0, 3).map((emoji) => (
            <button
              key={emoji}
              onClick={() => onToggleReaction(emoji)}
              className="w-6 h-6 rounded hover:bg-black/5 dark:hover:bg-white/5 text-[12px] flex items-center justify-center"
              title={`React ${emoji}`}
            >
              {emoji}
            </button>
          ))}
          <span
            style={{ backgroundColor: tokens.border }}
            className="w-[1px] h-3.5 mx-0.5"
          />
          <button
            onClick={onReply}
            title="Quote reply"
            style={{ color: tokens.textSecondary }}
            className="w-6 h-6 rounded hover:bg-black/5 dark:hover:bg-white/5 flex items-center justify-center"
          >
            <Reply className="w-3.5 h-3.5" strokeWidth={1.75} />
          </button>
          <button
            onClick={() => onCopy(msg.text, msg.id)}
            title="Copy message"
            style={{ color: tokens.textSecondary }}
            className="w-6 h-6 rounded hover:bg-black/5 dark:hover:bg-white/5 flex items-center justify-center"
          >
            {copiedId === msg.id ? (
              <Check className="w-3.5 h-3.5" style={{ color: tokens.accent }} />
            ) : (
              <Copy className="w-3.5 h-3.5" strokeWidth={1.75} />
            )}
          </button>
          <button
            onClick={onTogglePin}
            title={msg.pinned ? 'Unpin message' : 'Pin message'}
            style={{
              color: msg.pinned ? tokens.accent : tokens.textSecondary,
            }}
            className="w-6 h-6 rounded hover:bg-black/5 dark:hover:bg-white/5 flex items-center justify-center"
          >
            <Pin className="w-3.5 h-3.5" strokeWidth={1.75} />
          </button>
        </div>
      )}

      <div className="flex items-start gap-3">
        {/* Left Column: Avatar or Hover Timestamp */}
        <div className="w-7 shrink-0 flex justify-center">
          {!isGrouped ? (
            <div
              style={{
                backgroundColor:
                  msg.senderId === 'me'
                    ? tokens.accentSolid
                    : isDark
                    ? '#27272A'
                    : '#18181B',
                color: '#F4F4F5',
              }}
              className="w-7 h-7 rounded-[6px] flex items-center justify-center text-[10.5px] font-semibold mt-0.5"
            >
              {msg.senderInitials}
            </div>
          ) : (
            <span
              style={{ color: tokens.textMuted }}
              className={`font-mono-tabular text-[10px] leading-[20px] transition-opacity ${
                hovered ? 'opacity-100' : 'opacity-0'
              }`}
            >
              {msg.timestamp.replace(/\s?[AP]M/, '')}
            </span>
          )}
        </div>

        {/* Right Column: Header + Body + Attachments */}
        <div className="flex-1 min-w-0">
          {!isGrouped && (
            <div className="flex items-baseline gap-2 mb-0.5">
              <span className="text-[13px] font-semibold tracking-[-0.01em]">
                {msg.senderName}
              </span>
              <span
                style={{ color: tokens.textMuted }}
                className="font-mono-tabular text-[11px]"
              >
                {msg.timestamp}
              </span>
              {msg.pinned && (
                <span
                  style={{ color: tokens.accent }}
                  className="text-[10.5px] font-medium flex items-center gap-0.5"
                >
                  <Pin className="w-2.5 h-2.5" /> Pinned
                </span>
              )}
            </div>
          )}

          {/* Quoted Reply Callout */}
          {msg.quote && (
            <div
              style={{
                borderLeftColor: tokens.accent,
                backgroundColor: tokens.sidebarBg,
              }}
              className="border-l-2 pl-2.5 py-1 pr-2 rounded-r-[4px] mb-1.5 text-[12px]"
            >
              <div className="font-medium text-[11.5px]">
                {msg.quote.senderName}
              </div>
              <div
                style={{ color: tokens.textSecondary }}
                className="truncate"
              >
                {msg.quote.text}
              </div>
            </div>
          )}

          {/* Primary Message Text */}
          <div
            style={{ color: tokens.textPrimary }}
            className="text-[13.5px] leading-[1.5] break-words"
          >
            {renderFormattedText(msg.text)}
          </div>

          {/* Inline File / Trace Attachment Card */}
          {msg.attachment && (
            <div
              style={{
                backgroundColor: tokens.elevatedBg,
                borderColor: tokens.border,
              }}
              className="mt-2 max-w-[420px] rounded-[7px] border p-2.5 flex items-center justify-between gap-3"
            >
              <div className="flex items-center gap-2.5 min-w-0">
                <div
                  style={{
                    backgroundColor: tokens.sidebarBg,
                    borderColor: tokens.border,
                    color: tokens.accent,
                  }}
                  className="w-8 h-8 rounded-[5px] border flex items-center justify-center shrink-0"
                >
                  <FileText className="w-4 h-4" strokeWidth={1.75} />
                </div>
                <div className="min-w-0">
                  <div className="font-mono-tabular text-[12px] font-medium truncate">
                    {msg.attachment.name}{' '}
                    <span style={{ color: tokens.textMuted }}>
                      · {msg.attachment.size}
                    </span>
                  </div>
                  <div
                    style={{ color: tokens.textMuted }}
                    className="text-[11px] truncate mt-0.5"
                  >
                    {msg.attachment.meta}
                  </div>
                </div>
              </div>

              <button
                onClick={() => onPreviewAttachment(msg.attachment)}
                style={{
                  backgroundColor: tokens.sidebarBg,
                  borderColor: tokens.border,
                  color: tokens.textPrimary,
                }}
                className="px-2.5 py-1 rounded-[5px] border text-[11.5px] font-medium shrink-0 hover:border-[#15803D] transition-colors"
              >
                Inspect
              </button>
            </div>
          )}

          {/* Rich Inline Code Block */}
          {msg.codeBlock && (
            <div
              style={{
                backgroundColor: tokens.codeBg,
                borderColor: tokens.border,
              }}
              className="mt-2 rounded-[7px] border overflow-hidden"
            >
              <div
                style={{
                  borderBottom: `1px solid ${tokens.border}`,
                  color: tokens.textMuted,
                }}
                className="px-3 py-1.5 flex items-center justify-between text-[11px] font-mono-tabular"
              >
                <span>
                  {msg.codeBlock.filename || msg.codeBlock.language}
                </span>
                <button
                  onClick={() =>
                    onCopy(msg.codeBlock.code, `${msg.id}-code`)
                  }
                  className="flex items-center gap-1 hover:opacity-80"
                >
                  {copiedId === `${msg.id}-code` ? (
                    <>
                      <Check
                        className="w-3 h-3"
                        style={{ color: tokens.accent }}
                      />
                      <span style={{ color: tokens.accent }}>Copied</span>
                    </>
                  ) : (
                    <>
                      <Copy className="w-3 h-3" />
                      <span>Copy</span>
                    </>
                  )}
                </button>
              </div>
              <pre className="p-3 font-mono-tabular text-[12px] leading-[1.55] overflow-x-auto">
                <code>{msg.codeBlock.code}</code>
              </pre>
            </div>
          )}

          {/* Restrained Reaction Pills */}
          {msg.reactions && msg.reactions.length > 0 && (
            <div className="flex flex-wrap items-center gap-1.5 mt-1.5">
              {msg.reactions.map((r) => (
                <button
                  key={r.emoji}
                  onClick={() => onToggleReaction(r.emoji)}
                  style={{
                    backgroundColor: r.active
                      ? tokens.accentTint
                      : tokens.elevatedBg,
                    borderColor: r.active ? tokens.accent : tokens.border,
                    color: r.active ? tokens.accent : tokens.textSecondary,
                  }}
                  className="px-2 py-0.5 rounded-[5px] border text-[11.5px] flex items-center gap-1 transition-colors"
                >
                  <span>{r.emoji}</span>
                  <span className="font-mono-tabular text-[11px]">
                    {r.count}
                  </span>
                </button>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}