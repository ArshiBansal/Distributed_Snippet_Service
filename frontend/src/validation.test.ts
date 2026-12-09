import { describe, expect, it } from "vitest";
import { pageAfterDeletingItem } from "./pagination";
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
  tags: "",
};

describe("pageAfterDeletingItem", () => {
  it("moves back when deleting the only item on the last page", () => {
    expect(pageAfterDeletingItem(3, 21, 10)).toBe(2);
  });

  it("keeps the current page when it still has results", () => {
    expect(pageAfterDeletingItem(2, 20, 10)).toBe(2);
  });
});

describe("validateDraft", () => {
  it("accepts a normal snippet and rejects content above the byte limit", () => {
    expect(validateDraft(emptyDraft)).toBeNull();
    expect(validateDraft({ ...emptyDraft, content: "x".repeat(100_001) }))
      .toBe("Snippet content must be 100 KB or smaller.");
  });

  it("measures UTF-8 bytes and validates the optional password", () => {
    expect(validateDraft({ ...emptyDraft, password: "abc" }))
      .toBe("Snippet passwords must be 4 to 72 UTF-8 bytes.");
    expect(validateDraft({ ...emptyDraft, password: "éé" })).toBeNull();
    expect(validateDraft({ ...emptyDraft, password: "🙂".repeat(19) }))
      .toBe("Snippet passwords must be 4 to 72 UTF-8 bytes.");
  });

  it("accepts valid tags and rejects invalid tag values", () => {
    expect(validateDraft({ ...emptyDraft, tags: "backend, Java_2" })).toBeNull();
    expect(validateDraft({ ...emptyDraft, tags: "valid, invalid!" })).toContain("Use up to 12 tags");
  });
});
