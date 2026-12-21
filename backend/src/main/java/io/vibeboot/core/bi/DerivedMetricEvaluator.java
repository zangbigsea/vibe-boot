package io.vibeboot.core.bi;

import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * 衍生计算指标安全四则公式解析与求值器：
 * 支持引用基础指标变量（{@code ${metric_field}} 或 {@code metric_field}）、数字常量与 {@code + - * / ()} 运算，
 * 全程采用 {@link BigDecimal} 高精度计算并内置自动防除零保护。
 */
public final class DerivedMetricEvaluator {

    private static final int DIV_SCALE = 6;

    private DerivedMetricEvaluator() {
    }

    /**
     * 提取衍生公式中引用的全部基础指标字段名。
     *
     * @param expression 衍生公式字符串
     * @return 引用的指标字段集合（有序）
     */
    public static Set<String> extractReferencedFields(String expression) {
        List<Token> tokens = tokenize(expression);
        Set<String> refs = new LinkedHashSet<>();
        for (Token token : tokens) {
            if (token.type == TokenType.VAR) {
                refs.add(token.text);
            }
        }
        return refs;
    }

    /**
     * 校验衍生公式语法合法性，并确认所引用的指标均存在于基础指标集合中（杜绝循环依赖与悬空引用）。
     *
     * @param expression      衍生公式字符串
     * @param baseMetricNames 可用基础指标字段名集合
     */
    public static void validateExpression(String expression, Set<String> baseMetricNames) {
        if (expression == null || expression.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "衍生指标计算公式不能为空");
        }
        List<Token> tokens = tokenize(expression);
        for (Token token : tokens) {
            if (token.type == TokenType.VAR && !baseMetricNames.contains(token.text)) {
                throw new BizException(ErrorCode.BAD_REQUEST,
                        "衍生指标公式引用了不存在或非基础聚合指标: " + token.text);
            }
        }
        Map<String, BigDecimal> dryValues = new HashMap<>();
        for (String name : baseMetricNames) {
            dryValues.put(name, BigDecimal.ONE);
        }
        evaluateTokens(tokens, dryValues);
    }

    /**
     * 根据基础指标实际值计算衍生指标结果（除数为 0 时安全返回 {@link BigDecimal#ZERO}）。
     *
     * @param expression 衍生公式字符串
     * @param values     基础指标字段值映射
     * @return 计算结果
     */
    public static BigDecimal evaluate(String expression, Map<String, BigDecimal> values) {
        List<Token> tokens = tokenize(expression);
        return evaluateTokens(tokens, values != null ? values : Map.of());
    }

    private static BigDecimal evaluateTokens(List<Token> tokens, Map<String, BigDecimal> values) {
        Parser parser = new Parser(tokens, values);
        BigDecimal result = parser.parseExpression();
        if (parser.hasNext()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "衍生指标公式存在多余字符: " + parser.peek().text);
        }
        return result;
    }

    private static List<Token> tokenize(String expr) {
        if (expr == null || expr.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "衍生指标计算公式不能为空");
        }
        List<Token> tokens = new ArrayList<>();
        int i = 0;
        int len = expr.length();
        while (i < len) {
            char ch = expr.charAt(i);
            if (Character.isWhitespace(ch)) {
                i++;
                continue;
            }
            switch (ch) {
                case '+' -> {
                    tokens.add(new Token(TokenType.PLUS, "+"));
                    i++;
                }
                case '-' -> {
                    tokens.add(new Token(TokenType.MINUS, "-"));
                    i++;
                }
                case '*' -> {
                    tokens.add(new Token(TokenType.MUL, "*"));
                    i++;
                }
                case '/' -> {
                    tokens.add(new Token(TokenType.DIV, "/"));
                    i++;
                }
                case '(' -> {
                    tokens.add(new Token(TokenType.LPAREN, "("));
                    i++;
                }
                case ')' -> {
                    tokens.add(new Token(TokenType.RPAREN, ")"));
                    i++;
                }
                case '$' -> {
                    if (i + 1 >= len || expr.charAt(i + 1) != '{') {
                        throw new BizException(ErrorCode.BAD_REQUEST, "衍生指标变量语法应为 ${field}");
                    }
                    int end = expr.indexOf('}', i + 2);
                    if (end < 0) {
                        throw new BizException(ErrorCode.BAD_REQUEST, "衍生指标变量缺少闭合括号 }");
                    }
                    String field = expr.substring(i + 2, end).trim();
                    BiSqlGuard.requireIdentifier(field);
                    tokens.add(new Token(TokenType.VAR, field));
                    i = end + 1;
                }
                default -> {
                    if (Character.isDigit(ch) || ch == '.') {
                        int start = i;
                        boolean dotSeen = ch == '.';
                        i++;
                        while (i < len) {
                            char c = expr.charAt(i);
                            if (Character.isDigit(c)) {
                                i++;
                            } else if (c == '.' && !dotSeen) {
                                dotSeen = true;
                                i++;
                            } else {
                                break;
                            }
                        }
                        String numStr = expr.substring(start, i);
                        try {
                            new BigDecimal(numStr);
                        } catch (NumberFormatException ex) {
                            throw new BizException(ErrorCode.BAD_REQUEST, "衍生指标公式包含非法数字: " + numStr);
                        }
                        tokens.add(new Token(TokenType.NUMBER, numStr));
                    } else if (Character.isLetter(ch) || ch == '_') {
                        int start = i;
                        i++;
                        while (i < len && (Character.isLetterOrDigit(expr.charAt(i)) || expr.charAt(i) == '_')) {
                            i++;
                        }
                        String ident = expr.substring(start, i);
                        tokens.add(new Token(TokenType.VAR, ident));
                    } else {
                        throw new BizException(ErrorCode.BAD_REQUEST, "衍生指标公式包含非法字符: " + ch);
                    }
                }
            }
        }
        if (tokens.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "衍生指标计算公式不能为空");
        }
        return tokens;
    }

    private enum TokenType {
        NUMBER, VAR, PLUS, MINUS, MUL, DIV, LPAREN, RPAREN
    }

    private record Token(TokenType type, String text) {
    }

    /** 递归下降算术表达式解析器 */
    private static final class Parser {
        private final List<Token> tokens;
        private final Map<String, BigDecimal> values;
        private int pos = 0;

        private Parser(List<Token> tokens, Map<String, BigDecimal> values) {
            this.tokens = tokens;
            this.values = values;
        }

        private boolean hasNext() {
            return pos < tokens.size();
        }

        private Token peek() {
            return tokens.get(pos);
        }

        private Token consume() {
            return tokens.get(pos++);
        }

        private BigDecimal parseExpression() {
            BigDecimal left = parseTerm();
            while (hasNext() && (peek().type == TokenType.PLUS || peek().type == TokenType.MINUS)) {
                Token op = consume();
                BigDecimal right = parseTerm();
                left = op.type == TokenType.PLUS ? left.add(right) : left.subtract(right);
            }
            return left;
        }

        private BigDecimal parseTerm() {
            BigDecimal left = parseFactor();
            while (hasNext() && (peek().type == TokenType.MUL || peek().type == TokenType.DIV)) {
                Token op = consume();
                BigDecimal right = parseFactor();
                if (op.type == TokenType.MUL) {
                    left = left.multiply(right);
                } else {
                    // 自动防除零保护：除数为 0 时安全返回 0
                    if (right.compareTo(BigDecimal.ZERO) == 0) {
                        left = BigDecimal.ZERO;
                    } else {
                        left = left.divide(right, DIV_SCALE, RoundingMode.HALF_UP);
                    }
                }
            }
            return left;
        }

        private BigDecimal parseFactor() {
            if (!hasNext()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "衍生指标公式语法不完整");
            }
            Token t = peek();
            if (t.type == TokenType.PLUS) {
                consume();
                return parseFactor();
            }
            if (t.type == TokenType.MINUS) {
                consume();
                return parseFactor().negate();
            }
            if (t.type == TokenType.LPAREN) {
                consume();
                BigDecimal val = parseExpression();
                if (!hasNext() || peek().type != TokenType.RPAREN) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "衍生指标公式缺少右括号 )");
                }
                consume();
                return val;
            }
            if (t.type == TokenType.NUMBER) {
                consume();
                return new BigDecimal(t.text);
            }
            if (t.type == TokenType.VAR) {
                consume();
                BigDecimal val = values.get(t.text);
                return val != null ? val : BigDecimal.ZERO;
            }
            throw new BizException(ErrorCode.BAD_REQUEST, "衍生指标公式遇到意外符号: " + t.text);
        }
    }
}
