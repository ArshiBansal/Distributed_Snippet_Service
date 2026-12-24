import type {
  Account, Snippet, SnippetDraft, SnippetPage, SnippetVersion, Workspace, WorkspaceActivity,
  WorkspaceInvitation, WorkspaceMember, WorkspaceRole,
} from "./types";

const TOKEN_KEY = "snippet-session";

export class ApiError extends Error {
  constructor(message: string, public readonly status: number) {
    super(message);
    this.name = "ApiError";
  }
}

export function isInvalidSessionError(error: unknown): boolean {
  return error instanceof ApiError && error.status === 401;
}

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export function saveToken(token: string | null): void {
  if (token) localStorage.setItem(TOKEN_KEY, token);
  else localStorage.removeItem(TOKEN_KEY);
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  const token = getToken();
  if (token) headers.set("Authorization", `Bearer ${token}`);
  if (init.body) headers.set("Content-Type", "application/json");
  const response = await fetch(`/api${path}`, { ...init, headers });
  const contentType = response.headers.get("content-type") ?? "";
  const payload: unknown = contentType.includes("application/json")
    ? await response.json()
    : await response.text();
  if (!response.ok) {
    const message = typeof payload === "object" && payload !== null
      && "error" in payload && typeof payload.error === "string"
      ? payload.error
      : "The request could not be completed.";
    throw new ApiError(message, response.status);
  }
  return payload as T;
}

export const api = {
  me: () => request<Account>("/auth/me"),
  authenticate: (mode: "login" | "register", username: string, password: string) =>
    request<{ token: string; user: Account }>(`/auth/${mode}`, {
      method: "POST",
      body: JSON.stringify({ username, password }),
    }),
  logout: () => request<{ ok: boolean }>("/auth/logout", { method: "POST" }),
  changePassword: (currentPassword: string, newPassword: string) =>
    request<{ ok: boolean }>("/auth/password", {
      method: "PUT",
      body: JSON.stringify({ currentPassword, newPassword }),
    }),
  revokeSessions: () => request<{ ok: boolean }>("/auth/sessions/revoke", { method: "POST" }),
  deleteAccount: (password: string) =>
    request<void>("/auth/me", { method: "DELETE", body: JSON.stringify({ password }) }),
  list: (scope: "public" | "mine" | "favorites" | "workspace", query: string, page: number, workspaceId?: number) => {
    const params = new URLSearchParams({ q: query, page: String(page), size: "10" });
    if (scope === "workspace" && workspaceId === undefined) {
      throw new ApiError("Choose a workspace before loading its snippets.", 400);
    }
    const path = scope === "favorites" ? "/snippets/favorites"
      : scope === "mine" ? "/snippets/mine"
        : scope === "workspace" ? `/workspaces/${workspaceId}/snippets` : "/snippets";
    return request<SnippetPage>(`${path}?${params}`);
  },
  get: (id: string, password?: string) =>
    request<Snippet>(`/snippets/${encodeURIComponent(id)}`, {
      headers: password ? { "X-Snippet-Password": password } : undefined,
    }),
  raw: async (id: string, password?: string) => {
    const headers = new Headers();
    const token = getToken();
    if (token) headers.set("Authorization", `Bearer ${token}`);
    if (password) headers.set("X-Snippet-Password", password);
    const response = await fetch(`/api/snippets/${encodeURIComponent(id)}/raw`, { headers });
    if (!response.ok) throw new ApiError("Unable to load raw snippet.", response.status);
    return response.blob();
  },
  save: (id: string | null, draft: SnippetDraft, workspaceId?: number) =>
    request<Snippet>(id ? `/snippets/${encodeURIComponent(id)}`
      : workspaceId ? `/workspaces/${workspaceId}/snippets` : "/snippets", {
      method: id ? "PUT" : "POST",
      body: JSON.stringify({
        title: draft.title,
        content: draft.content,
        language: draft.language,
        visibility: draft.visibility,
        password: draft.password || null,
        expiresIn: draft.expiresIn === "keep" || !draft.expiresIn ? null : Number(draft.expiresIn),
        keepExpiration: draft.expiresIn === "keep",
        clearPassword: draft.clearPassword,
        tags: draft.tags.split(",").map((tag) => tag.trim()).filter(Boolean),
      }),
    }),
  remove: (id: string) => request<void>(`/snippets/${encodeURIComponent(id)}`, { method: "DELETE" }),
  history: (id: string) => request<SnippetVersion[]>(`/snippets/${encodeURIComponent(id)}/versions`),
  restore: (id: string, version: number) =>
    request<Snippet>(`/snippets/${encodeURIComponent(id)}/versions/${version}/restore`, { method: "POST" }),
  rotateLink: (id: string) =>
    request<Snippet>(`/snippets/${encodeURIComponent(id)}/rotate-link`, { method: "POST" }),
  favorite: (id: string, password?: string) =>
    request<{ favorite: boolean }>(`/snippets/${encodeURIComponent(id)}/favorite`, {
      method: "POST",
      headers: password ? { "X-Snippet-Password": password } : undefined,
    }),
  unfavorite: (id: string) =>
    request<{ favorite: boolean }>(`/snippets/${encodeURIComponent(id)}/favorite`, { method: "DELETE" }),
  workspaces: () => request<Workspace[]>("/workspaces"),
  createWorkspace: (name: string) =>
    request<Workspace>("/workspaces", { method: "POST", body: JSON.stringify({ name }) }),
  workspaceMembers: (workspaceId: number) =>
    request<WorkspaceMember[]>(`/workspaces/${workspaceId}/members`),
  inviteWorkspaceMember: (workspaceId: number, username: string, role: WorkspaceRole) =>
    request<WorkspaceInvitation>(`/workspaces/${workspaceId}/invitations`, {
      method: "POST", body: JSON.stringify({ username, role }),
    }),
  workspaceInvitations: (workspaceId: number) =>
    request<WorkspaceInvitation[]>(`/workspaces/${workspaceId}/invitations`),
  cancelWorkspaceInvitation: (workspaceId: number, invitationId: number) =>
    request<void>(`/workspaces/${workspaceId}/invitations/${invitationId}`, { method: "DELETE" }),
  pendingWorkspaceInvitations: () =>
    request<WorkspaceInvitation[]>("/workspaces/invitations"),
  acceptWorkspaceInvitation: (invitationId: number) =>
    request<{ ok: boolean }>(`/workspaces/invitations/${invitationId}/accept`, { method: "POST" }),
  declineWorkspaceInvitation: (invitationId: number) =>
    request<{ ok: boolean }>(`/workspaces/invitations/${invitationId}/decline`, { method: "POST" }),
  workspaceActivity: (workspaceId: number) =>
    request<WorkspaceActivity[]>(`/workspaces/${workspaceId}/activity`),
  updateWorkspaceMember: (workspaceId: number, member: WorkspaceMember, role: WorkspaceRole) =>
    request<WorkspaceMember>(`/workspaces/${workspaceId}/members/${member.accountId}`, {
      method: "PUT", body: JSON.stringify({ username: member.username, role }),
    }),
  removeWorkspaceMember: (workspaceId: number, member: WorkspaceMember) =>
    request<void>(`/workspaces/${workspaceId}/members/${member.accountId}`, { method: "DELETE" }),
  transferWorkspace: (workspaceId: number, accountId: number) =>
    request<{ ok: boolean }>(`/workspaces/${workspaceId}/transfer`, {
      method: "POST", body: JSON.stringify({ accountId }),
    }),
  deleteWorkspace: (workspaceId: number) =>
    request<void>(`/workspaces/${workspaceId}`, { method: "DELETE" }),
};
