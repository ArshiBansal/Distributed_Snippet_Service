import type { ReactNode } from "react";

type Token = { kind: string; value: string };

const KEYWORDS = new Set([
  "as", "async", "await", "break", "case", "catch", "class", "const", "continue", "create", "def", "delete", "do",
  "else", "enum", "export", "extends", "false", "finally", "for", "from", "fun", "function",
  "if", "implements", "import", "in", "insert", "interface", "join", "let", "match", "new",
  "null", "of", "package", "private", "protected", "public", "return", "select", "static", "struct",
  "switch", "table", "this", "throw", "true", "update", "where",
  "try", "type", "var", "void", "while", "yield",
]);

function tokenize(source: string, language: string): Token[] {
  if (/^(plain ?text|plaintext|text)$/i.test(language)) return [{ kind: "plain", value: source }];
  const hashComments = /^(python|py|ruby|rb|shell|bash|sh|yaml|yml)$/i.test(language);
  const sqlComments = /^(sql|postgres|postgresql)$/i.test(language);
  const commentPattern = hashComments
    ? String.raw`\/\/[^\n]*|\/\*[\s\S]*?\*\/|#[^\n]*|<!--[\s\S]*?-->`
    : sqlComments
      ? String.raw`\/\/[^\n]*|\/\*[\s\S]*?\*\/|--[^\n]*|<!--[\s\S]*?-->`
      : String.raw`\/\/[^\n]*|\/\*[\s\S]*?\*\/|<!--[\s\S]*?-->`;
  const pattern = new RegExp(
    `(${commentPattern}|"(?:\\\\.|[^"\\\\])*"|'(?:\\\\.|[^'\\\\])*'|\`(?:\\\\.|[^\`\\\\])*\`|\\b[A-Za-z_$][\\w$]*\\b|\\b\\d+(?:\\.\\d+)?\\b)`,
    "g",
  );
  const tokens: Token[] = [];
  let cursor = 0;
  for (const match of source.matchAll(pattern)) {
    const index = match.index ?? 0;
    if (index > cursor) tokens.push({ kind: "plain", value: source.slice(cursor, index) });
    const value = match[0];
    let kind = "plain";
    if (/^(\/\/|\/\*|#|--|<!--)/.test(value)) kind = "comment";
    else if (/^["'`]/.test(value)) kind = "string";
    else if (/^\d/.test(value)) kind = "number";
    else if (KEYWORDS.has(value)) kind = "keyword";
    tokens.push({ kind, value });
    cursor = index + value.length;
  }
  if (cursor < source.length) tokens.push({ kind: "plain", value: source.slice(cursor) });
  return tokens;
}

export function SyntaxCode({ code, language }: { code: string; language: string }) {
  const children: ReactNode[] = tokenize(code, language).map((token, index) =>
    token.kind === "plain"
      ? token.value
      : <span className={`syntax-${token.kind}`} key={index}>{token.value}</span>);
  return <code>{children}</code>;
}
