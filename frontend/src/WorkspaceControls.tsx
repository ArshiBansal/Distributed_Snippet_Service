import { useEffect, useRef, useState } from "react";
import type { FormEvent } from "react";
import { api } from "./api";
import type { Workspace, WorkspaceMember, WorkspaceRole } from "./types";

interface WorkspaceControlsProps {
  workspaces: Workspace[];
  selectedId: number | null;
  onSelect: (workspaceId: number | null) => void;
  onRefresh: (selectId?: number) => Promise<void>;
}

export function WorkspaceControls({ workspaces, selectedId, onSelect, onRefresh }: WorkspaceControlsProps) {
  const [open, setOpen] = useState(false);
  const [activeId, setActiveId] = useState<number | null>(selectedId);
  const [members, setMembers] = useState<WorkspaceMember[]>([]);
  const [membersLoading, setMembersLoading] = useState(false);
  const [memberRevision, setMemberRevision] = useState(0);
  const [name, setName] = useState("");
  const [username, setUsername] = useState("");
  const [inviteRole, setInviteRole] = useState<WorkspaceRole>("EDITOR");
  const [message, setMessage] = useState("");
  const [busy, setBusy] = useState(false);
  const dialogRef = useRef<HTMLElement>(null);

  useEffect(() => {
    if (!open) return;
    const previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    dialogRef.current?.focus();
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") setOpen(false);
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => {
      window.removeEventListener("keydown", handleKeyDown);
      if (previousFocus?.isConnected) previousFocus.focus();
    };
  }, [open]);

  useEffect(() => {
    if (open && activeId !== null) {
      let active = true;
      setMessage("");
      setMembersLoading(true);
      api.workspaceMembers(activeId).then((result) => {
        if (active) setMembers(result);
      }).catch((error: unknown) => {
        if (active) setMessage(error instanceof Error ? error.message : "Could not load workspace members.");
      }).finally(() => {
        if (active) setMembersLoading(false);
      });
      return () => { active = false; };
    }
    setMembers([]);
    setMembersLoading(false);
  }, [open, activeId, memberRevision]);

  async function createWorkspace(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setMessage("");
    try {
      const created = await api.createWorkspace(name);
      setName("");
      setActiveId(created.id);
      onSelect(created.id);
      await onRefresh(created.id);
      setMemberRevision((value) => value + 1);
    } catch (error) {
      setMessage(error instanceof Error ? error.message : "Could not create workspace.");
    } finally {
      setBusy(false);
    }
  }

  async function inviteMember(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (activeId === null) return;
    setBusy(true);
    setMessage("");
    try {
      await api.inviteWorkspaceMember(activeId, username, inviteRole);
      setUsername("");
      setMemberRevision((value) => value + 1);
    } catch (error) {
      setMessage(error instanceof Error ? error.message : "Could not invite this account.");
    } finally {
      setBusy(false);
    }
  }

  async function changeRole(member: WorkspaceMember, role: WorkspaceRole) {
    if (activeId === null) return;
    setBusy(true);
    setMessage("");
    try {
      await api.updateWorkspaceMember(activeId, member, role);
      setMemberRevision((value) => value + 1);
    } catch (error) {
      setMessage(error instanceof Error ? error.message : "Could not update member access.");
    } finally {
      setBusy(false);
    }
  }

  async function removeMember(member: WorkspaceMember) {
    if (activeId === null || !window.confirm(`Remove ${member.username} from this workspace?`)) return;
    setBusy(true);
    setMessage("");
    try {
      await api.removeWorkspaceMember(activeId, member);
      setMemberRevision((value) => value + 1);
    } catch (error) {
      setMessage(error instanceof Error ? error.message : "Could not remove this member.");
    } finally {
      setBusy(false);
    }
  }

  async function transferOwnership(accountId: number) {
    if (activeId === null || !window.confirm("Transfer workspace ownership? You will become an editor.")) return;
    setBusy(true);
    setMessage("");
    try {
      await api.transferWorkspace(activeId, accountId);
      await onRefresh();
      setMemberRevision((value) => value + 1);
    } catch (error) {
      setMessage(error instanceof Error ? error.message : "Could not transfer ownership.");
    } finally {
      setBusy(false);
    }
  }

  async function deleteWorkspace() {
    if (activeId === null || !window.confirm("Delete this workspace and all its snippets? This cannot be undone.")) return;
    setBusy(true);
    setMessage("");
    try {
      await api.deleteWorkspace(activeId);
      setActiveId(null);
      onSelect(null);
      await onRefresh();
    } catch (error) {
      setMessage(error instanceof Error ? error.message : "Could not delete workspace.");
    } finally {
      setBusy(false);
    }
  }

  const activeWorkspace = workspaces.find((workspace) => workspace.id === activeId) ?? null;

  return (
    <>
      <div className="workspace-controls">
        <label className="sr-only" htmlFor="workspace-select">Snippet library</label>
        <select id="workspace-select" value={selectedId ?? ""}
          onChange={(event) => onSelect(event.target.value ? Number(event.target.value) : null)}>
          <option value="">Personal snippets</option>
          {workspaces.map((workspace) => (
            <option value={workspace.id} key={workspace.id}>
              {workspace.name} · {workspace.role.toLowerCase()}
            </option>
          ))}
        </select>
        <button className="text-button" type="button" onClick={() => {
          setActiveId(selectedId ?? workspaces[0]?.id ?? null);
          setMessage("");
          setOpen(true);
        }}>Manage teams</button>
      </div>
      {open && (
        <div className="modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) setOpen(false); }}>
          <section ref={dialogRef} className="dialog team-dialog" role="dialog" aria-modal="true" aria-labelledby="team-dialog-title" tabIndex={-1}>
            <button className="dialog-close" type="button" aria-label="Close workspace manager" onClick={() => setOpen(false)}>×</button>
            <p className="eyebrow">SHARED WORKSPACES</p>
            <h2 id="team-dialog-title">Manage teams</h2>
            <p className="dialog-copy">Owners manage members and can transfer ownership. Editors can create and edit snippets; viewers can read. Workspace snippets are visible only to members.</p>
            <form className="inline-form" aria-busy={busy} onSubmit={(event) => void createWorkspace(event)}>
              <label className="field-label" htmlFor="workspace-name">Create a workspace</label>
              <div className="button-row">
                <input id="workspace-name" maxLength={80} value={name} onChange={(event) => setName(event.target.value)}
                  placeholder="Team name" required />
                <button className="button button-primary" type="submit" disabled={busy}>Create</button>
              </div>
            </form>
            {workspaces.length > 0 && <>
              <label className="field-label" htmlFor="managed-workspace">Workspace</label>
              <select id="managed-workspace" value={activeId ?? ""} onChange={(event) => setActiveId(Number(event.target.value))}>
                {workspaces.map((workspace) => <option value={workspace.id} key={workspace.id}>{workspace.name} · {workspace.role.toLowerCase()}</option>)}
              </select>
              {activeWorkspace?.owned && <form className="inline-form" aria-busy={busy} onSubmit={(event) => void inviteMember(event)}>
                <label className="field-label" htmlFor="invite-username">Invite existing username</label>
                <div className="button-row">
                  <input id="invite-username" value={username} maxLength={32} onChange={(event) => setUsername(event.target.value)}
                    autoComplete="off" placeholder="Username" required />
                  <select aria-label="New member role" value={inviteRole} onChange={(event) => setInviteRole(event.target.value as WorkspaceRole)}>
                    <option value="EDITOR">Editor</option><option value="VIEWER">Viewer</option>
                  </select>
                  <button className="button button-primary" type="submit" disabled={busy}>Invite</button>
                </div>
              </form>}
              <div className="member-list" aria-live="polite" aria-busy={busy || membersLoading}>
                {members.map((member) => (
                  <div className="member-row" key={member.accountId}>
                    <span><strong>{member.username}</strong><small>{member.role.toLowerCase()}</small></span>
                    {activeWorkspace?.owned && member.role !== "OWNER" && <div className="button-row">
                      <select aria-label={`Role for ${member.username}`} value={member.role}
                        onChange={(event) => void changeRole(member, event.target.value as WorkspaceRole)} disabled={busy}>
                        <option value="EDITOR">Editor</option><option value="VIEWER">Viewer</option>
                      </select>
                      <button className="text-button" type="button" onClick={() => void transferOwnership(member.accountId)} disabled={busy}>
                        Make owner
                      </button>
                      <button className="text-button danger-text" type="button" onClick={() => void removeMember(member)} disabled={busy}>
                        Remove
                      </button>
                    </div>}
                  </div>
                ))}
                {membersLoading && <p className="empty-state" role="status">Loading workspace members…</p>}
                {!membersLoading && members.length === 0 && !message && <p className="empty-state">No members found.</p>}
              </div>
              {activeWorkspace?.owned && <button className="button button-danger" type="button" onClick={() => void deleteWorkspace()} disabled={busy}>
                Delete workspace and snippets
              </button>}
            </>}
            {workspaces.length === 0 && <p className="empty-state">Create a workspace to collaborate with other existing accounts.</p>}
            {busy && <p className="field-hint" role="status">Saving workspace changes…</p>}
            {message && <p className="notice" role="alert">{message}</p>}
          </section>
        </div>
      )}
    </>
  );
}
