/**
 * Safe recursive-descent arithmetic expression evaluator (no eval/Function).
 * Supports +, -, *, /, %, ^, parentheses, and decimal numbers.
 */
export function evaluateMathExpression(rawExpression) {
  if (typeof rawExpression !== "string" || !rawExpression.trim()) {
    throw new Error("Expression is required.");
  }

  const sanitized = rawExpression
    .replace(/×/g, "*")
    .replace(/÷/g, "/")
    .replace(/\s+/g, "");

  if (!/^[0-9+\-*/%^().]+$/.test(sanitized)) {
    throw new Error("Unsupported characters in math expression.");
  }

  let pos = 0;

  function peek() {
    return sanitized[pos];
  }

  function consume() {
    return sanitized[pos++];
  }

  function parseExpression() {
    let value = parseTerm();
    while (peek() === "+" || peek() === "-") {
      const op = consume();
      const right = parseTerm();
      value = op === "+" ? value + right : value - right;
    }
    return value;
  }

  function parseTerm() {
    let value = parsePower();
    while (peek() === "*" || peek() === "/" || peek() === "%") {
      const op = consume();
      const right = parsePower();
      if ((op === "/" || op === "%") && right === 0) {
        throw new Error("Division by zero.");
      }
      if (op === "*") value *= right;
      else if (op === "/") value /= right;
      else value %= right;
    }
    return value;
  }

  function parsePower() {
    let base = parseUnary();
    if (peek() === "^") {
      consume();
      const exponent = parsePower();
      return Math.pow(base, exponent);
    }
    return base;
  }

  function parseUnary() {
    if (peek() === "+") {
      consume();
      return parseUnary();
    }
    if (peek() === "-") {
      consume();
      return -parseUnary();
    }
    return parsePrimary();
  }

  function parsePrimary() {
    if (peek() === "(") {
      consume();
      const val = parseExpression();
      if (consume() !== ")") {
        throw new Error("Unclosed parenthesis.");
      }
      return val;
    }

    const start = pos;
    let seenDot = false;
    while (pos < sanitized.length) {
      const ch = sanitized[pos];
      if (ch >= "0" && ch <= "9") {
        pos++;
      } else if (ch === "." && !seenDot) {
        seenDot = true;
        pos++;
      } else {
        break;
      }
    }

    if (pos === start) {
      throw new Error(`Unexpected token at position ${pos}.`);
    }

    const num = Number(sanitized.slice(start, pos));
    if (!Number.isFinite(num)) {
      throw new Error("Invalid number.");
    }
    return num;
  }

  const result = parseExpression();
  if (pos !== sanitized.length) {
    throw new Error(`Unexpected trailing input at position ${pos}.`);
  }

  return {
    expression: rawExpression.trim(),
    result: Number(result.toFixed(10)),
  };
}
