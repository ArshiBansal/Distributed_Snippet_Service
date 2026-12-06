import { describe, expect, it } from "vitest";
import { validateDraft } from "./validation";
import type { SnippetDraft } from "./types";

const emptyDraft: SnippetDraft = {
  title: "A small snippet",
  content: "const ready = true;",
  language: "typescript",
  visibility: "PUBLIC",
  password: "",
  expiresIn: "",
  clearPassword: false,
};

describe("validateDraft", () => {
  it("accepts a normal snippet and rejects content above the byte limit", () => {
    expect(validateDraft(emptyDraft)).toBeNull();
    expect(validateDraft({ ...emptyDraft, content: "x".repeat(100_001) }))
      .toBe("Snippet content must be 100 KB or smaller.");
  });

  it("measures UTF-8 bytes and validates the optional password", () => {
    expect(validateDraft({ ...emptyDraft, password: "abc" }))
      .toBe("Snippet passwords must be 4 to 72 UTF-8 bytes.");
    expect(validateDraft({ ...emptyDraft, password: "🙂".repeat(19) }))
      .toBe("Snippet passwords must be 4 to 72 UTF-8 bytes.");
  });
});
