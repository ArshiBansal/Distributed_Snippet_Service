import { describe, expect, it } from "vitest";
import { ApiError, isInvalidSessionError } from "./api";

describe("isInvalidSessionError", () => {
  it("only treats an unauthorized response as an invalid session", () => {
    expect(isInvalidSessionError(new ApiError("Authentication is required.", 401))).toBe(true);
    expect(isInvalidSessionError(new ApiError("Server error.", 500))).toBe(false);
    expect(isInvalidSessionError(new TypeError("Network unavailable"))).toBe(false);
  });
});
