import type { Account, Snippet, SnippetDraft, SnippetPage, SnippetVersion } from "./types";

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
  list: (scope: "public" | "mine" | "favorites", query: string, page: number) => {
    const params = new URLSearchParams({ q: query, page: String(page), size: "10" });
    const path = scope === "favorites" ? "/snippets/favorites"
      : scope === "mine" ? "/snippets/mine" : "/snippets";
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
  save: (id: string | null, draft: SnippetDraft) =>
    request<Snippet>(id ? `/snippets/${encodeURIComponent(id)}` : "/snippets", {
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
};
