import { describe, expect, it } from "vitest";
import { diffLines } from "./DiffView";

describe("diffLines", () => {
  it("labels additions and removals while preserving shared lines", () => {
    expect(diffLines("keep\nold", "keep\nnew")).toEqual([
      { kind: "same", text: "keep" },
      { kind: "removed", text: "old" },
      { kind: "added", text: "new" },
    ]);
  });

  it("declines a diff that exceeds the cell budget", () => {
    expect(diffLines("a\nb", "c\nd", 2)).toBeNull();
  });
});
