import { describe, expect, it } from "vitest";
import { prepareSnippetSave } from "./workflows";
import type { SnippetDraft } from "./types";

const draft: SnippetDraft = {
  title: "Team snippet",
  content: "const ready = true;",
  language: "typescript",
  visibility: "PUBLIC",
  password: "",
  expiresIn: "",
  clearPassword: false,
  tags: "",
};

describe("prepareSnippetSave", () => {
  it("keeps a new personal snippet's selected visibility", () => {
    const result = prepareSnippetSave(null, null, null, draft);

    expect(result.workspaceId).toBeNull();
    expect(result.draft).toBe(draft);
  });

  it("forces new workspace snippets to private visibility", () => {
    const result = prepareSnippetSave(null, null, 12, draft);

    expect(result.workspaceId).toBe(12);
    expect(result.draft.visibility).toBe("PRIVATE");
    expect(draft.visibility).toBe("PUBLIC");
  });

  it("continues editing in the snippet's original workspace after selection changes", () => {
    const result = prepareSnippetSave("snippet-id", 12, 34, draft);

    expect(result.workspaceId).toBe(12);
    expect(result.draft.visibility).toBe("PRIVATE");
  });

  it("keeps personal snippets outside a workspace when editing from a workspace view", () => {
    const result = prepareSnippetSave("snippet-id", null, 34, draft);

    expect(result.workspaceId).toBeNull();
    expect(result.draft).toBe(draft);
  });
});
