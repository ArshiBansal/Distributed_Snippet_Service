import { useEffect, useRef, useState } from "react";
import type { FormEvent } from "react";
import { api } from "./api";

interface AccountSettingsProps {
  open: boolean;
  onClose: () => void;
  onSessionEnded: (message: string) => void;
}

export function AccountSettings({ open, onClose, onSessionEnded }: AccountSettingsProps) {
  const [message, setMessage] = useState("");
  const [busy, setBusy] = useState(false);
  const dialogRef = useRef<HTMLElement>(null);

  useEffect(() => {
    if (!open) return;
    const previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    dialogRef.current?.querySelector<HTMLElement>("input")?.focus();
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") onClose();
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => {
      window.removeEventListener("keydown", handleKeyDown);
      if (previousFocus?.isConnected) previousFocus.focus();
    };
  }, [open, onClose]);

  if (!open) return null;

  async function changePassword(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const currentPassword = String(form.get("currentPassword") ?? "");
    const newPassword = String(form.get("newPassword") ?? "");
    const confirmation = String(form.get("confirmPassword") ?? "");
    if (new TextEncoder().encode(newPassword).length < 10 || new TextEncoder().encode(newPassword).length > 72) {
      setMessage("New password must be between 10 and 72 UTF-8 bytes.");
      return;
    }
    if (newPassword !== confirmation) {
      setMessage("The new passwords do not match.");
      return;
    }
    setBusy(true);
    setMessage("");
    try {
      await api.changePassword(currentPassword, newPassword);
      onSessionEnded("Password changed. All sessions were revoked; sign in again.");
    } catch (error) {
      setMessage(error instanceof Error ? error.message : "Could not change password.");
    } finally {
      setBusy(false);
    }
  }

  async function revokeSessions() {
    if (!window.confirm("Revoke every active session, including this one? You will need to sign in again.")) return;
    setBusy(true);
    setMessage("");
    try {
      await api.revokeSessions();
      onSessionEnded("All sessions were revoked. Sign in again to continue.");
    } catch (error) {
      setMessage(error instanceof Error ? error.message : "Could not revoke sessions.");
    } finally {
      setBusy(false);
    }
  }

  async function deleteAccount(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const password = String(new FormData(event.currentTarget).get("deletePassword") ?? "");
    if (!window.confirm("Delete your account and personal snippets? This cannot be undone. Shared workspace ownership must be transferred first.")) return;
    setBusy(true);
    setMessage("");
    try {
      await api.deleteAccount(password);
      onSessionEnded("Account deleted.");
    } catch (error) {
      setMessage(error instanceof Error ? error.message : "Could not delete the account.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) onClose(); }}>
      <section ref={dialogRef} className="dialog settings-dialog" role="dialog" aria-modal="true"
        aria-labelledby="account-settings-title" aria-busy={busy} tabIndex={-1}>
        <button className="dialog-close" type="button" aria-label="Close account settings" onClick={onClose}>×</button>
        <p className="eyebrow">ACCOUNT SECURITY</p>
        <h2 id="account-settings-title">Account settings</h2>
        <p className="dialog-copy">Password changes and session revocation sign you out everywhere.</p>
        <form onSubmit={(event) => void changePassword(event)}>
          <label className="field-label" htmlFor="currentPassword">Current password</label>
          <input id="currentPassword" name="currentPassword" type="password" autoComplete="current-password" required />
          <label className="field-label" htmlFor="newPassword">New password</label>
          <input id="newPassword" name="newPassword" type="password" autoComplete="new-password" maxLength={72} required />
          <label className="field-label" htmlFor="confirmPassword">Confirm new password</label>
          <input id="confirmPassword" name="confirmPassword" type="password" autoComplete="new-password" maxLength={72} required />
          <button className="button button-primary auth-submit" type="submit" disabled={busy}>Change password</button>
        </form>
        <div className="settings-section">
          <h3>Sessions</h3>
          <p className="dialog-copy">Sign out all devices and revoke every active session token.</p>
          <button className="button button-quiet" type="button" onClick={() => void revokeSessions()} disabled={busy}>
            Revoke all sessions
          </button>
        </div>
        <form className="settings-section" onSubmit={(event) => void deleteAccount(event)}>
          <h3>Delete account</h3>
          <p className="dialog-copy">Your personal snippets and favorites will be removed. Shared workspace snippets are retained; transfer any workspaces you own first.</p>
          <label className="field-label" htmlFor="deletePassword">Confirm with your password</label>
          <input id="deletePassword" name="deletePassword" type="password" autoComplete="current-password" required />
          <button className="button button-danger" type="submit" disabled={busy}>Delete account</button>
        </form>
        {message && <p className="notice" role="alert">{message}</p>}
        {busy && <p className="field-hint" role="status">Updating account security…</p>}
      </section>
    </div>
  );
}
