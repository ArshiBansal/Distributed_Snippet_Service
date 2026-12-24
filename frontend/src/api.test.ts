import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError, api, isInvalidSessionError } from "./api";
import type { SnippetDraft } from "./types";

describe("isInvalidSessionError", () => {
  it("only treats an unauthorized response as an invalid session", () => {
    expect(isInvalidSessionError(new ApiError("Authentication is required.", 401))).toBe(true);
    expect(isInvalidSessionError(new ApiError("Server error.", 500))).toBe(false);
    expect(isInvalidSessionError(new TypeError("Network unavailable"))).toBe(false);
  });
});

describe("api.save", () => {
  const draft: SnippetDraft = {
    title: "Workflow test",
    content: "const ready = true;",
    language: "typescript",
    visibility: "PRIVATE",
    password: "",
    expiresIn: "",
    clearPassword: false,
    tags: "frontend, tests",
  };

  beforeEach(() => {
    vi.stubGlobal("localStorage", { getItem: () => "session-token" });
    vi.stubGlobal("fetch", vi.fn().mockImplementation(async () => new Response("{}", {
      status: 200,
      headers: { "Content-Type": "application/json" },
    })));
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("creates a workspace snippet with its private visibility and session token", async () => {
    await api.save(null, draft, 17);

    expect(fetch).toHaveBeenCalledOnce();
    const [url, init] = vi.mocked(fetch).mock.calls[0];
    expect(url).toBe("/api/workspaces/17/snippets");
    expect(init?.method).toBe("POST");
    expect(new Headers(init?.headers).get("Authorization")).toBe("Bearer session-token");
    expect(JSON.parse(String(init?.body))).toMatchObject({
      visibility: "PRIVATE",
      tags: ["frontend", "tests"],
    });
  });

  it("updates an existing snippet through its personal snippet route", async () => {
    await api.save("snippet-1", draft, 17);

    const [url, init] = vi.mocked(fetch).mock.calls[0];
    expect(url).toBe("/api/snippets/snippet-1");
    expect(init?.method).toBe("PUT");
  });

  it("creates an invitation instead of adding a workspace member immediately", async () => {
    await api.inviteWorkspaceMember(17, "teammate", "EDITOR");

    const [url, init] = vi.mocked(fetch).mock.calls[0];
    expect(url).toBe("/api/workspaces/17/invitations");
    expect(init?.method).toBe("POST");
    expect(JSON.parse(String(init?.body))).toEqual({ username: "teammate", role: "EDITOR" });
  });

  it("loads the invitation inbox and lets the recipient accept or decline", async () => {
    await api.pendingWorkspaceInvitations();
    await api.acceptWorkspaceInvitation(42);
    await api.declineWorkspaceInvitation(43);

    expect(vi.mocked(fetch).mock.calls.map(([url, init]) => [url, init?.method])).toEqual([
      ["/api/workspaces/invitations", undefined],
      ["/api/workspaces/invitations/42/accept", "POST"],
      ["/api/workspaces/invitations/43/decline", "POST"],
    ]);
  });

  it("loads workspace history and allows owners to review or cancel pending invitations", async () => {
    await api.workspaceActivity(17);
    await api.workspaceInvitations(17);
    await api.cancelWorkspaceInvitation(17, 42);

    expect(vi.mocked(fetch).mock.calls.map(([url, init]) => [url, init?.method])).toEqual([
      ["/api/workspaces/17/activity", undefined],
      ["/api/workspaces/17/invitations", undefined],
      ["/api/workspaces/17/invitations/42", "DELETE"],
    ]);
  });
});
