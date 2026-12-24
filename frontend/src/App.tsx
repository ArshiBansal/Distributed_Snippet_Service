import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import type { FormEvent } from "react";
import { ApiError, api, getToken, isInvalidSessionError, saveToken } from "./api";
import { pageAfterDeletingItem } from "./pagination";
import { validateDraft } from "./validation";
import { DiffView } from "./DiffView";
import { SyntaxCode } from "./SyntaxCode";
import { AccountSettings } from "./AccountSettings";
import { WorkspaceControls } from "./WorkspaceControls";
import { prepareSnippetSave } from "./workflows";
import type { Account, Snippet, SnippetDraft, SnippetSummary, SnippetVersion, Visibility, Workspace } from "./types";

const blankDraft = (): SnippetDraft => ({
  title: "",
  content: "",
  language: "plaintext",
  visibility: "PUBLIC",
  password: "",
  expiresIn: "",
  clearPassword: false,
  tags: "",
});

function prettyDate(date: string): string {
  return new Date(date).toLocaleDateString(undefined, { month: "short", day: "numeric", year: "numeric" });
}

function expirationStatus(expiresAt: string): string {
  const remaining = new Date(expiresAt).getTime() - Date.now();
  if (remaining <= 0) return "Expired";
  const hours = Math.ceil(remaining / 3_600_000);
  if (hours < 24) return `Expires in ${hours}h`;
  const days = Math.ceil(hours / 24);
  return `Expires in ${days}d`;
}

function App() {
  const [account, setAccount] = useState<Account | null>(null);
  const [authOpen, setAuthOpen] = useState(false);
  const [authMode, setAuthMode] = useState<"login" | "register">("login");
  const [authMessage, setAuthMessage] = useState("");
  const [sessionMessage, setSessionMessage] = useState("");
  const [scope, setScope] = useState<"public" | "mine" | "favorites" | "workspace">("public");
  const [selectedWorkspaceId, setSelectedWorkspaceId] = useState<number | null>(null);
  const [workspaces, setWorkspaces] = useState<Workspace[]>([]);
  const [workspaceError, setWorkspaceError] = useState("");
  const [accountSettingsOpen, setAccountSettingsOpen] = useState(false);
  const [query, setQuery] = useState("");
  const [searchInput, setSearchInput] = useState("");
  const [page, setPage] = useState(1);
  const [items, setItems] = useState<SnippetSummary[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(false);
  const [listError, setListError] = useState("");
  const [saveLoading, setSaveLoading] = useState(false);
  const [draft, setDraft] = useState<SnippetDraft>(blankDraft);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [editingWorkspaceId, setEditingWorkspaceId] = useState<number | null>(null);
  const [editingHadPassword, setEditingHadPassword] = useState(false);
  const [formMessage, setFormMessage] = useState("");
  const [selected, setSelected] = useState<Snippet | null>(null);
  const [viewPassword, setViewPassword] = useState("");
  const [passwordTarget, setPasswordTarget] = useState<string | null>(null);
  const [passwordInput, setPasswordInput] = useState("");
  const [passwordMessage, setPasswordMessage] = useState("");
  const [history, setHistory] = useState<SnippetVersion[] | null>(null);
  const [historyMessage, setHistoryMessage] = useState("");
  const [historyVersion, setHistoryVersion] = useState<SnippetVersion | null>(null);
  const [compareVersion, setCompareVersion] = useState<SnippetVersion | null>(null);
  const [conflictLatest, setConflictLatest] = useState<Snippet | null>(null);
  const [favoriteMessage, setFavoriteMessage] = useState("");
  const [copyMessage, setCopyMessage] = useState("");
  const sharedLinkHandled = useRef(false);
  const latestListRequest = useRef(0);

  const loadSnippets = useCallback(async () => {
    const requestId = ++latestListRequest.current;
    setLoading(true);
    try {
      const result = await api.list(scope, query, page, selectedWorkspaceId ?? undefined);
      if (requestId !== latestListRequest.current) return;
      setItems(result.items);
      setTotal(result.total);
      setListError("");
    } catch (error) {
      if (requestId !== latestListRequest.current) return;
      setItems([]);
      setTotal(0);
      setListError(error instanceof Error ? error.message : "Could not load snippets.");
    } finally {
      if (requestId === latestListRequest.current) setLoading(false);
    }
  }, [scope, query, page, selectedWorkspaceId]);

  const refreshWorkspaces = useCallback(async (selectId?: number) => {
    const result = await api.workspaces();
    setWorkspaces(result);
    setWorkspaceError("");
    if (selectId !== undefined) setSelectedWorkspaceId(selectId);
    else if (selectedWorkspaceId !== null && !result.some((workspace) => workspace.id === selectedWorkspaceId)) {
      setSelectedWorkspaceId(null);
      setScope((current) => current === "workspace" ? "mine" : current);
    }
  }, [selectedWorkspaceId]);

  useEffect(() => {
    if (!account) {
      setWorkspaces([]);
      setSelectedWorkspaceId(null);
      setScope((current) => current === "workspace" ? "public" : current);
      return;
    }
    let active = true;
    api.workspaces().then((result) => {
      if (!active) return;
      setWorkspaces(result);
      setWorkspaceError("");
    }).catch((error: unknown) => {
      if (active) setWorkspaceError(error instanceof Error ? error.message : "Could not load workspaces.");
    });
    return () => { active = false; };
  }, [account]);

  useEffect(() => {
    if (!getToken()) {
      setAccount(null);
      return;
    }
    let active = true;
    api.me().then((user) => {
      if (active) {
        setAccount(user);
        setSessionMessage("");
      }
    }).catch((error: unknown) => {
      if (!active) return;
      if (isInvalidSessionError(error)) {
        saveToken(null);
        setAccount(null);
        setSessionMessage("Your saved session is no longer valid. Please sign in again.");
      } else {
        const detail = error instanceof Error ? `: ${error.message}` : "";
        setSessionMessage(`Could not verify your saved session${detail}. Your sign-in is still saved.`);
      }
    });
    return () => { active = false; };
  }, []);

  useEffect(() => {
    void loadSnippets();
    return () => { latestListRequest.current += 1; };
  }, [loadSnippets]);

  const pageCount = useMemo(() => Math.max(1, Math.ceil(total / 10)), [total]);
  const isEditing = editingId !== null;

  function updateDraft<K extends keyof SnippetDraft>(key: K, value: SnippetDraft[K]) {
    setDraft((current) => ({ ...current, [key]: value }));
  }

  async function handleAuth(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const formData = new FormData(event.currentTarget);
    try {
      const result = await api.authenticate(
        authMode,
        String(formData.get("username") ?? ""),
        String(formData.get("password") ?? ""),
      );
      saveToken(result.token);
      setAccount(result.user);
      setSessionMessage("");
      setScope("mine");
      setPage(1);
      setAuthOpen(false);
      setAuthMessage("");
      setFormMessage("");
    } catch (error) {
      setAuthMessage(error instanceof Error ? error.message : "Unable to authenticate.");
    }
  }

  async function signOut() {
    let warning = "";
    try {
      await api.logout();
    } catch (error) {
      warning = `The local token was removed, but the server session could not be revoked: ${error instanceof Error ? error.message : "request failed"}`;
    }
    saveToken(null);
    setAccount(null);
    setSelectedWorkspaceId(null);
    setSessionMessage("");
    setScope("public");
    setSelected(null);
    resetEditor();
    if (warning) setFormMessage(warning);
  }

  function finishAccountSession(message: string) {
    saveToken(null);
    setAccount(null);
    setSelectedWorkspaceId(null);
    setScope("public");
    setSelected(null);
    setAccountSettingsOpen(false);
    setSessionMessage(message);
    resetEditor();
  }

  function resetEditor() {
    setDraft(blankDraft());
    setEditingId(null);
    setEditingWorkspaceId(null);
    setEditingHadPassword(false);
    setConflictLatest(null);
    setFormMessage("");
  }

  async function openSnippet(id: string, password?: string) {
    try {
      const snippet = await api.get(id, password);
      setSelected(snippet);
      setViewPassword(password ?? "");
      setPasswordTarget(null);
      setPasswordInput("");
      setPasswordMessage("");
      setHistory(null);
      setHistoryVersion(null);
      setCompareVersion(null);
      setConflictLatest(null);
      setFavoriteMessage("");
      setCopyMessage("");
    } catch (error) {
      if (error instanceof ApiError && error.status === 401 && error.message.includes("snippet password")) {
        setPasswordTarget(id);
        if (passwordTarget !== id) setPasswordInput("");
        setPasswordMessage(error.message);
      } else {
        setFormMessage(error instanceof Error ? error.message : "Unable to open snippet.");
      }
    }
  }

  useEffect(() => {
    const sharedId = new URLSearchParams(window.location.search).get("snippet");
    if (sharedId && !sharedLinkHandled.current) {
      sharedLinkHandled.current = true;
      void openSnippet(sharedId);
    }
  }, []);

  useEffect(() => {
    if (!authOpen && !passwordTarget && !selected) return;
    const previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    const focusTimer = window.setTimeout(() => {
      document.querySelector<HTMLElement>(".modal-backdrop [role='dialog'] input, .modal-backdrop [role='dialog'] button")?.focus();
    }, 0);
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key !== "Escape") return;
      if (passwordTarget) setPasswordTarget(null);
      else if (selected) setSelected(null);
      else if (authOpen) setAuthOpen(false);
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => {
      window.clearTimeout(focusTimer);
      window.removeEventListener("keydown", handleKeyDown);
      if (previousFocus?.isConnected) previousFocus.focus();
    };
  }, [authOpen, passwordTarget, selected]);

  async function saveSnippet(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!account) {
      setAuthMode("login");
      setAuthOpen(true);
      setFormMessage("Sign in or create an account before saving a snippet.");
      return;
    }
    const error = validateDraft(draft);
    if (error) {
      setFormMessage(error);
      return;
    }
    setSaveLoading(true);
    try {
      const { workspaceId: savedWorkspaceId, draft: savedDraft } = prepareSnippetSave(
        editingId, editingWorkspaceId, selectedWorkspaceId, draft,
      );
      const saved = await api.save(editingId, savedDraft, savedWorkspaceId ?? undefined);
      resetEditor();
      setScope(savedWorkspaceId === null ? "mine" : "workspace");
      setPage(1);
      setQuery("");
      setSearchInput("");
      setSelected(saved);
    } catch (saveError) {
      if (saveError instanceof ApiError && saveError.status === 409 && editingId) {
        setFormMessage("Another update landed while you were editing. Compare the latest version with your draft before choosing how to continue.");
        try {
          setConflictLatest(await api.get(editingId));
        } catch (reloadError) {
          setFormMessage(`The snippet changed concurrently, but the latest version could not be loaded: ${reloadError instanceof Error ? reloadError.message : "request failed"}`);
        }
      } else {
        setFormMessage(saveError instanceof Error ? saveError.message : "Unable to save snippet.");
      }
    } finally {
      setSaveLoading(false);
    }
  }

  function editSnippet(snippet: Snippet) {
    setDraft({
      title: snippet.title,
      content: snippet.content,
      language: snippet.language,
      visibility: snippet.visibility,
      password: "",
      expiresIn: "keep",
      clearPassword: false,
      tags: snippet.tags.join(", "),
    });
    setEditingId(snippet.id);
    setEditingWorkspaceId(scope === "workspace" ? selectedWorkspaceId : null);
    setEditingHadPassword(snippet.hasPassword);
    setConflictLatest(null);
    setSelected(null);
    setFormMessage("");
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  async function deleteSnippet() {
    if (!selected || !window.confirm("Delete this snippet and its version history? This cannot be undone.")) return;
    try {
      const wasOnCurrentPage = items.some((item) => item.id === selected.id);
      await api.remove(selected.id);
      setSelected(null);
      setHistory(null);
      if (wasOnCurrentPage) {
        const nextPage = pageAfterDeletingItem(page, total, 10);
        setPage(nextPage);
        setTotal((currentTotal) => Math.max(0, currentTotal - 1));
        if (nextPage === page) await loadSnippets();
      } else {
        await loadSnippets();
      }
    } catch (error) {
      setFormMessage(error instanceof Error ? error.message : "Unable to delete snippet.");
    }
  }

  async function loadHistory() {
    if (!selected) return;
    setHistoryMessage("");
    try {
      setHistory(await api.history(selected.id));
      setCompareVersion(null);
    } catch (error) {
      setHistoryMessage(error instanceof Error ? error.message : "Unable to load version history.");
    }
  }

  async function restoreVersion(version: SnippetVersion) {
    if (!selected || !window.confirm(`Restore version ${version.version}? This creates a new version and keeps the current sharing settings.`)) return;
    try {
      const restored = await api.restore(selected.id, version.version);
      setSelected(restored);
      setHistoryVersion(null);
      setCompareVersion(null);
      await loadHistory();
      await loadSnippets();
    } catch (error) {
      setHistoryMessage(error instanceof Error ? error.message : "Unable to restore this version.");
    }
  }

  async function toggleFavorite() {
    if (!selected) return;
    setFavoriteMessage("");
    try {
      const result = selected.isFavorite
        ? await api.unfavorite(selected.id)
        : await api.favorite(selected.id, viewPassword || undefined);
      setSelected({ ...selected, isFavorite: result.favorite });
      if (scope === "favorites" && !result.favorite) {
        const wasOnCurrentPage = items.some((item) => item.id === selected.id);
        if (wasOnCurrentPage) {
          latestListRequest.current += 1;
          const nextPage = pageAfterDeletingItem(page, total, 10);
          setTotal((currentTotal) => Math.max(0, currentTotal - 1));
          if (nextPage === page) {
            await loadSnippets();
          } else {
            setPage(nextPage);
          }
        } else {
          await loadSnippets();
        }
      }
    } catch (error) {
      setFavoriteMessage(error instanceof Error ? error.message : "Unable to update favorites.");
    }
  }

  async function revokeSharedLink() {
    if (!selected?.isOwner || selected.visibility === "PRIVATE") return;
    if (!window.confirm("Make this snippet private? Anyone using its shared link will lose access.")) return;
    try {
      const updated = await api.save(selected.id, {
        title: selected.title,
        content: selected.content,
        language: selected.language,
        visibility: "PRIVATE",
        password: "",
        expiresIn: "keep",
        clearPassword: false,
        tags: selected.tags.join(", "),
      });
      setSelected({ ...updated, isFavorite: selected.isFavorite });
      setCopyMessage("Shared access was revoked. The old link is now private.");
      await loadSnippets();
    } catch (error) {
      setFavoriteMessage(error instanceof Error ? error.message : "Unable to revoke shared access.");
    }
  }

  async function rotateSharedLink() {
    if (!selected?.isOwner || selected.visibility === "PRIVATE") return;
    if (!window.confirm("Rotate this link? The current URL will stop working for everyone.")) return;
    try {
      const rotated = await api.rotateLink(selected.id);
      setSelected(rotated);
      window.history.replaceState(null, "", `/?snippet=${encodeURIComponent(rotated.id)}`);
      setHistory(null);
      setHistoryVersion(null);
      setCompareVersion(null);
      setCopyMessage("Link rotated. The old URL no longer works; copy the new link to share it.");
      await loadSnippets();
    } catch (error) {
      setFavoriteMessage(error instanceof Error ? error.message : "Unable to rotate the shared link.");
    }
  }

  async function openRaw() {
    if (!selected) return;
    const rawWindow = window.open("about:blank", "_blank");
    if (!rawWindow) {
      setFormMessage("Your browser blocked the Raw window. Allow pop-ups and try again.");
      return;
    }
    rawWindow.opener = null;
    try {
      const blob = await api.raw(selected.id, viewPassword || undefined);
      const url = URL.createObjectURL(blob);
      rawWindow.location.replace(url);
      window.setTimeout(() => URL.revokeObjectURL(url), 60_000);
    } catch (error) {
      rawWindow.close();
      setFormMessage(error instanceof Error ? error.message : "Unable to load raw snippet.");
    }
  }

  async function copySnippetLink() {
    if (!selected) return;
    const link = `${window.location.origin}/?snippet=${encodeURIComponent(selected.id)}`;
    try {
      await navigator.clipboard.writeText(link);
      setCopyMessage("Link copied.");
    } catch {
      setCopyMessage(link);
    }
  }

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPage(1);
    setQuery(searchInput.trim());
  }

  function selectWorkspace(workspaceId: number | null) {
    setSelectedWorkspaceId(workspaceId);
    setScope(workspaceId === null ? "mine" : "workspace");
    setPage(1);
    setQuery("");
    setSearchInput("");
    if (!isEditing) {
      setDraft((current) => ({
        ...current,
        visibility: workspaceId === null ? "PUBLIC" : "PRIVATE",
      }));
    }
  }

  const selectedWorkspace = workspaces.find((workspace) => workspace.id === selectedWorkspaceId) ?? null;
  const workspaceCanWrite = selectedWorkspace?.role !== "VIEWER";

  return (
    <>
      <header className="topbar">
        <a className="brand" href="/" aria-label="Snippet home">
          <span className="brand-mark">&lt;/&gt;</span><span>snippet<span className="brand-dot">.</span></span>
        </a>
        <div className="top-actions">
          <span className="account-label">{account ? `Signed in as ${account.username}` : "Not signed in"}</span>
          {account
            ? <>
              <button className="button button-quiet" type="button" onClick={() => setAccountSettingsOpen(true)}>Account settings</button>
              <button className="button button-quiet" type="button" onClick={() => void signOut()}>Sign out</button>
            </>
            : <button className="button button-quiet" type="button" onClick={() => { setAuthMode("login"); setAuthOpen(true); }}>Sign in</button>}
        </div>
      </header>

      <main className="page">
        {sessionMessage && <p className="notice" role="alert">{sessionMessage}</p>}
        <section className="hero">
          <div>
            <p className="eyebrow"><span className="status-pip" /> A quiet place for your code</p>
            <h1>Share a snippet.<br /><span>Keep the context.</span></h1>
            <p className="hero-copy">Save a small piece of code, choose who can see it, and come back whenever you need it.</p>
          </div>
          <div className="hero-decoration" aria-hidden="true"><span>01</span><i /><span>101</span><i /><span>010</span></div>
        </section>

        <section className="workspace">
          <section className="editor-panel panel">
            <div className="panel-heading">
              <div><p className="eyebrow">YOUR WORKSPACE</p><h2>{isEditing ? "Edit snippet" : "New snippet"}</h2></div>
              {isEditing && <span className="version-label">NEW VERSION</span>}
            </div>
            <form onSubmit={saveSnippet} aria-busy={saveLoading}>
              <label className="field-label" htmlFor="snippet-title">Title</label>
              <input id="snippet-title" maxLength={120} value={draft.title} placeholder="A useful little function"
                onChange={(event) => updateDraft("title", event.target.value)} required />
              <div className="editor-meta">
                <label className="field-label" htmlFor="snippet-language">Language</label>
                <input id="snippet-language" maxLength={32} value={draft.language}
                  onChange={(event) => updateDraft("language", event.target.value)} />
                <span className="editor-hint">Plain text is always safe to share</span>
              </div>
              <label className="field-label" htmlFor="snippet-tags">Tags <span>comma-separated, up to 12</span></label>
              <input id="snippet-tags" maxLength={320} value={draft.tags} placeholder="e.g. backend, utilities"
                onChange={(event) => updateDraft("tags", event.target.value)} />
              <div className="code-wrap">
                <div className="line-count" aria-hidden="true">
                  {Array.from({ length: Math.max(1, draft.content.split("\n").length) }, (_, index) => index + 1).join("\n")}
                </div>
                <textarea aria-label="Snippet content" value={draft.content} spellCheck={false} autoCapitalize="off" autoComplete="off"
                  placeholder="// Paste or write your snippet here…"
                  onChange={(event) => updateDraft("content", event.target.value)} required />
              </div>
              <div className="form-grid">
                <div><label className="field-label" htmlFor="visibility">Who can view</label>
                  <select id="visibility" value={draft.visibility}
                    disabled={editingId === null ? selectedWorkspaceId !== null : editingWorkspaceId !== null}
                    onChange={(event) => updateDraft("visibility", event.target.value as Visibility)}>
                    <option value="PUBLIC">Public — listed for everyone</option>
                    <option value="UNLISTED">Unlisted — link only</option>
                    <option value="PRIVATE">Private — only you</option>
                  </select>
                </div>
                <div><label className="field-label" htmlFor="expiration">Expires</label>
                  <select id="expiration" value={draft.expiresIn} onChange={(event) => updateDraft("expiresIn", event.target.value)}>
                    <option value="">Never</option>
                    <option value="3600">In 1 hour</option>
                    <option value="86400">In 1 day</option>
                    <option value="604800">In 7 days</option>
                    <option value="2592000">In 30 days</option>
                    {isEditing && <option value="keep">Keep current expiration</option>}
                  </select>
                </div>
              </div>
              <div className="password-field">
                <label className="field-label" htmlFor="snippet-password">
                  Optional view password <span>{isEditing && editingHadPassword ? "Leave blank to keep current" : "4–72 UTF-8 bytes"}</span>
                </label>
                <input id="snippet-password" type="password" maxLength={72} value={draft.password}
                  placeholder="Protect this snippet" onChange={(event) => updateDraft("password", event.target.value)} />
                {isEditing && editingHadPassword && (
                  <label className="checkbox-line"><input type="checkbox" checked={draft.clearPassword}
                    onChange={(event) => updateDraft("clearPassword", event.target.checked)} /> Remove the current password</label>
                )}
              </div>
              <div className="form-footer">
                <span className="size-note">{new TextEncoder().encode(draft.content).length.toLocaleString()} / 100,000 bytes</span>
                <div className="button-row">
                  {isEditing && <button className="button button-quiet" type="button" onClick={resetEditor}>Cancel edit</button>}
                  <button className="button button-primary" type="submit" disabled={saveLoading || (!isEditing && !workspaceCanWrite)}>
                    {saveLoading ? "Saving…" : isEditing ? "Save version" : selectedWorkspace ? "Save to workspace" : "Create snippet"}
                    <span aria-hidden="true">↗</span>
                  </button>
                </div>
              </div>
              {!isEditing && selectedWorkspace?.role === "VIEWER" &&
                <p className="field-hint" role="status">Viewer access is read-only. Choose an editor workspace or personal snippets to create a snippet.</p>}
              {formMessage && <p className="notice" role="status">{formMessage}</p>}
              {conflictLatest && <section className="conflict-panel" aria-label="Concurrent edit conflict">
                <h3>Review the other update</h3>
                <p className="view-info">Latest is version {conflictLatest.version}. Your unsaved content is still preserved above.</p>
                <DiffView before={conflictLatest.content} after={draft.content}
                  beforeLabel={`Latest · v${conflictLatest.version}`} afterLabel="Your draft" />
                <div className="button-row">
                  <button className="button button-quiet" type="button" onClick={() => editSnippet(conflictLatest)}>
                    Load latest and discard my draft
                  </button>
                  <button className="button button-primary" type="submit">Save my draft as a new version</button>
                </div>
              </section>}
            </form>
          </section>

          <aside className="side-column">
            <section className="panel library-panel">
              <div className="library-heading">
                <div><p className="eyebrow">THE LIBRARY</p><h2>
                  {scope === "workspace" ? selectedWorkspace?.name ?? "Team snippets"
                    : scope === "mine" ? "My snippets" : scope === "favorites" ? "Favorites" : "Public snippets"}
                </h2></div>
                {account && <div className="library-scopes">
                  <button className="text-button" onClick={() => {
                    setSelectedWorkspaceId(null);
                    setScope(scope === "mine" ? "public" : "mine");
                    setPage(1);
                  }}>
                    {scope === "mine" ? "Public" : "Mine"}
                  </button>
                  <button className="text-button" onClick={() => {
                    setSelectedWorkspaceId(null);
                    setScope("favorites");
                    setPage(1);
                  }}>Favorites</button>
                </div>}
              </div>
              {account && <WorkspaceControls workspaces={workspaces} selectedId={selectedWorkspaceId}
                onSelect={selectWorkspace} onRefresh={refreshWorkspaces} />}
              {workspaceError && <p className="notice" role="alert">{workspaceError}
                <button className="text-button" type="button" onClick={() => void refreshWorkspaces()}>Retry</button>
              </p>}
              <form className="search-form" onSubmit={search}>
                <label className="sr-only" htmlFor="search-query">Search snippets</label>
                <input id="search-query" type="search" maxLength={100} value={searchInput}
                  placeholder="Search snippets…" onChange={(event) => setSearchInput(event.target.value)} />
                <button type="submit" aria-label="Search">⌕</button>
              </form>
              <div className="snippet-list" aria-live="polite" aria-busy={loading}>
                {loading ? <p className="empty-state" role="status">Loading snippets…</p>
                  : listError ? <div className="empty-state"><p role="alert">{listError}</p>
                    <button className="text-button" type="button" onClick={() => void loadSnippets()}>Try again</button></div>
                  : items.length === 0 ? <p className="empty-state">
                    {scope === "mine" ? "You have not saved any snippets yet."
                      : scope === "favorites" ? "Save snippets with the star button and they will appear here."
                        : scope === "workspace" ? "This workspace has no snippets yet."
                          : "No public snippets yet. Your first one could be here."}
                  </p>
                    : items.map((snippet) => (
                      <button className="snippet-card" key={snippet.id} onClick={() => void openSnippet(snippet.id)}>
                        <span><span className="snippet-name">{snippet.title}</span>
                          <span className="snippet-sub">v{snippet.version} · {prettyDate(snippet.createdAt)}</span>
                          {snippet.tags.length > 0 && <span className="snippet-tag-list">
                            {snippet.tags.slice(0, 3).map((tag) => <span className="snippet-tag" key={tag}>{tag}</span>)}
                          </span>}
                        </span>
                        <span className="snippet-tags">
                          {snippet.visibility !== "PUBLIC" && <span className={`visibility-tag ${snippet.visibility.toLowerCase()}`}>{snippet.visibility.toLowerCase()}</span>}
                          {snippet.hasPassword && <span className="password-tag" title="Password protected">⌑</span>}
                          <span className="snippet-lang">{snippet.language}</span>
                        </span>
                      </button>
                    ))}
              </div>
              <div className="list-footer">
                <span>{total ? `${Math.min((page - 1) * 10 + items.length, total)} / ${total}` : "0 snippets"}</span>
                <div className="pager">
                  <button className="text-button" type="button" aria-label="Previous page" disabled={page <= 1} onClick={() => setPage((value) => value - 1)}>←</button>
                  <span>{page} / {pageCount}</span>
                  <button className="text-button" type="button" aria-label="Next page" disabled={page >= pageCount} onClick={() => setPage((value) => value + 1)}>→</button>
                </div>
              </div>
            </section>
            <div className="privacy-note"><span className="lock-icon">◇</span><p><strong>Your snippets, your rules.</strong><br />Unlisted snippets stay out of search. Private snippets are only visible to your account.</p></div>
          </aside>
        </section>
        <footer><span>DISTRIBUTED SNIPPET SERVICE</span><span>Small thoughts. Shared carefully.</span></footer>
      </main>

      {authOpen && (
        <div className="modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setAuthOpen(false); }}>
          <section className="dialog" role="dialog" aria-modal="true" aria-labelledby="auth-title">
            <button className="dialog-close" aria-label="Close" onClick={() => setAuthOpen(false)}>×</button>
            <p className="eyebrow">YOUR ACCOUNT</p>
            <h2 id="auth-title">{authMode === "login" ? "Welcome back" : "Create your account"}</h2>
            <p className="dialog-copy">Sign in to create, manage, and keep track of your snippets.</p>
            <form onSubmit={handleAuth}>
              <label className="field-label" htmlFor="username">Username</label>
              <input id="username" name="username" autoComplete="username" minLength={3} maxLength={32} required />
              <label className="field-label" htmlFor="account-password">Password</label>
              <input id="account-password" name="password" type="password"
                autoComplete={authMode === "register" ? "new-password" : "current-password"}
                maxLength={72} required />
              {authMode === "register" && <span className="field-hint">Use 10–72 UTF-8 bytes.</span>}
              {authMessage && <p className="notice" role="alert">{authMessage}</p>}
              <button className="button button-primary auth-submit" type="submit">
                {authMode === "login" ? "Sign in" : "Create account"} <span>↗</span>
              </button>
            </form>
            <p className="auth-switch">
              {authMode === "login" ? "New here?" : "Already have an account?"}
              <button className="text-button" onClick={() => { setAuthMode(authMode === "login" ? "register" : "login"); setAuthMessage(""); }}>
                {authMode === "login" ? "Create an account" : "Sign in"}
              </button>
            </p>
          </section>
        </div>
      )}

      <AccountSettings open={accountSettingsOpen} onClose={() => setAccountSettingsOpen(false)}
        onSessionEnded={finishAccountSession} />

      {passwordTarget && (
        <div className="modal-backdrop">
          <section className="dialog" role="dialog" aria-modal="true" aria-labelledby="password-title">
            <button className="dialog-close" aria-label="Close" onClick={() => setPasswordTarget(null)}>×</button>
            <p className="eyebrow">PASSWORD PROTECTED</p><h2 id="password-title">Unlock snippet</h2>
            <p className="dialog-copy">Enter the password shared by the snippet owner.</p>
            <form onSubmit={(event) => { event.preventDefault(); void openSnippet(passwordTarget, passwordInput); }}>
              <label className="field-label" htmlFor="view-password">Snippet password</label>
              <input id="view-password" type="password" autoComplete="off" value={passwordInput}
                onChange={(event) => setPasswordInput(event.target.value)} required />
              {passwordMessage && <p className="notice" role="alert">{passwordMessage}</p>}
              <button className="button button-primary auth-submit" type="submit">View snippet <span>↗</span></button>
            </form>
          </section>
        </div>
      )}

      {selected && (
        <div className="modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setSelected(null); }}>
          <section className="dialog view-dialog" role="dialog" aria-modal="true" aria-labelledby="view-title">
            <button className="dialog-close" aria-label="Close" onClick={() => setSelected(null)}>×</button>
            <p className="eyebrow">{selected.language.toUpperCase()} · {selected.visibility.toLowerCase()}</p>
            <h2 id="view-title">{historyVersion ? `${historyVersion.title} · version ${historyVersion.version}` : selected.title}</h2>
            {selected.tags.length > 0 && <div className="snippet-tag-list view-tag-list">
              {selected.tags.map((tag) => <span className="snippet-tag" key={tag}>{tag}</span>)}
            </div>}
            <div className="view-tools">
              <span className="view-info">Version {selected.version} · Updated {new Date(selected.updatedAt).toLocaleString()}
                {selected.expiresAt && ` · ${expirationStatus(selected.expiresAt)} (${new Date(selected.expiresAt).toLocaleString()})`}
              </span>
              <div className="button-row">
                {selected.visibility !== "PRIVATE" && (
                  <button className="button button-small button-quiet" onClick={() => void copySnippetLink()}>Copy link</button>
                )}
                {account && <button className="button button-small button-quiet" onClick={() => void toggleFavorite()}>
                  {selected.isFavorite ? "★ Saved" : "☆ Save"}
                </button>}
                {selected.isOwner && <button className="button button-small button-quiet" onClick={() => void loadHistory()}>History</button>}
                <button className="button button-small button-quiet" onClick={() => void openRaw()}>Raw</button>
                {selected.isOwner && <>
                  <button className="button button-small button-quiet" onClick={() => editSnippet(selected)}>Manage access</button>
                  {selected.visibility !== "PRIVATE" && <button className="button button-small button-danger" onClick={() => void revokeSharedLink()}>
                    Revoke link
                  </button>}
                  {selected.visibility !== "PRIVATE" && <button className="button button-small button-quiet" onClick={() => void rotateSharedLink()}>
                    Rotate link
                  </button>}
                  {selected.hasPassword && <button className="button button-small button-quiet" onClick={() => {
                    editSnippet(selected);
                    window.setTimeout(() => document.getElementById("snippet-password")?.focus(), 0);
                  }}>Rotate password</button>}
                  <button className="button button-small button-danger" onClick={() => void deleteSnippet()}>Delete</button>
                </>}
              </div>
            </div>
            <pre className="view-code"><SyntaxCode
              code={historyVersion ? historyVersion.content : selected.content}
              language={historyVersion ? historyVersion.language : selected.language} /></pre>
            {copyMessage && <p className="copy-message" role="status">{copyMessage}</p>}
            {favoriteMessage && <p className="notice" role="alert">{favoriteMessage}</p>}
            {historyMessage && <p className="notice" role="alert">{historyMessage}</p>}
            {compareVersion && <DiffView before={selected.content} after={compareVersion.content}
              beforeLabel={`Current · v${selected.version}`}
              afterLabel={`Version ${compareVersion.version}`} />}
            {history && <div className="versions-panel">
              <h3>Version history</h3>
              {history.map((version) => (
                <div className="version-entry" key={version.version}>
                  <span>Version {version.version} · {new Date(version.createdAt).toLocaleString()}</span>
                  <span className="button-row">
                    <button className="text-button" onClick={() => { setHistoryVersion(version); setCompareVersion(null); }}>View</button>
                    <button className="text-button" onClick={() => setCompareVersion(version)}>Compare</button>
                    {selected.isOwner && version.version !== selected.version && <button className="text-button"
                      onClick={() => void restoreVersion(version)}>Restore</button>}
                  </span>
                </div>
              ))}
            </div>}
          </section>
        </div>
      )}
    </>
  );
}

export default App;
