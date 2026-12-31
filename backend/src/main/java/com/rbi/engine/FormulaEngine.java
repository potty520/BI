package com.rbi.engine;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 公式引擎 (M03-03)
 * 支持：
 *  - 聚合函数 SUM/AVG/COUNT/MAX/MIN（对单元格引用或数据集字段）
 *  - 逻辑 IF(cond, a, b)、比较运算
 *  - 字符串拼接 CONCAT / &
 *  - 单元格引用 A1、B2 与四则运算 + - * /
 *  - 数值格式
 * 采用递归下降解析，不依赖任何脚本引擎，安全可控。
 */
public class FormulaEngine {

    /** 自定义函数：名称 -> 公式模板，$1 $2 为参数。由插件接口注册。 */
    public static final java.util.concurrent.ConcurrentHashMap<String, String> PLUGINS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

    /** 求值上下文：单元格值映射 + 当前分组明细数据 */
    public static class Context {
        public Map<String, Object> cellValues = new HashMap<>();
        public List<Map<String, Object>> rows = new ArrayList<>();

        public Context cell(String ref, Object v) { cellValues.put(ref.toUpperCase(), v); return this; }
        public Context rows(List<Map<String, Object>> r) { rows = r == null ? new ArrayList<>() : r; return this; }
    }

    /** 对外入口：求值公式，返回 Object */
    public static Object eval(String expr, Context ctx) {
        if (expr == null || expr.trim().isEmpty()) return "";
        int depth = DEPTH.get();
        if (depth > 8) return "";
        DEPTH.set(depth + 1);
        try {
            return new Parser(expr.trim(), ctx).parseFormula();
        } catch (FormulaError error) {
            if (depth != 0) throw error;
            return error.getMessage();
        } finally {
            if (depth == 0) DEPTH.remove();
            else DEPTH.set(depth);
        }
    }

    private static String formulaLiteral(Object v) {
        if (v instanceof Number || v instanceof Boolean) return str(v);
        return "\"" + str(v).replace("\"", "") + "\"";
    }

    /** 按格式串格式化结果 */
    public static String format(Object v, String fmt) {
        if (v == null) return "";
        if (fmt == null || fmt.isEmpty() || "General".equalsIgnoreCase(fmt)) return String.valueOf(v);
        try {
            if (v instanceof Number) {
                java.text.DecimalFormat df = new java.text.DecimalFormat(fmt);
                return df.format(v);
            }
        } catch (Exception ignored) {}
        return String.valueOf(v);
    }

    // ---------------- 递归下降解析器 ----------------
    private static class FormulaError extends IllegalArgumentException {
        FormulaError(String message) { super(message); }
    }

    private static class Parser {
        private final String src;
        private final Context ctx;
        private int pos = 0;

        Parser(String src, Context ctx) { this.src = src; this.ctx = ctx; }

        Object parseFormula() {
            Object value = parseExpression();
            skipWs();
            if (peek(")")) throw new FormulaError("#ERROR! 多余的右括号");
            return value;
        }

        private void closeParenthesis() {
            skipWs();
            if (!peek(")")) throw new FormulaError("#ERROR! 缺少右括号");
            next();
        }

        Object parseExpression() {
            Object left = parseCompare();
            while (peek("+") || peek("-") || peek("&")) {
                String op = next();
                Object right = parseCompare();
                if ("&".equals(op)) {
                    left = str(left) + str(right);
                } else if ("+".equals(op)) {
                    // 字符串 + 也做拼接
                    if (left instanceof String || right instanceof String) left = str(left) + str(right);
                    else left = num(left) + num(right);
                } else if ("-".equals(op)) {
                    left = num(left) - num(right);
                }
            }
            return left;
        }

        Object parseCompare() {
            Object left = parseTerm();
            while (peek(">=") || peek("<=") || peek("!=") || peek("==") || peek(">") || peek("<") || peek("=")) {
                String op = peek(">=") || peek("<=") || peek("!=") || peek("==") ? src.substring(pos, pos+2) : src.substring(pos, pos+1);
                pos += op.length();
                Object right = parseTerm();
                int c = compare(left, right);
                switch (op) {
                    case ">": left = c > 0; break;
                    case "<": left = c < 0; break;
                    case ">=": left = c >= 0; break;
                    case "<=": left = c <= 0; break;
                    case "=": case "==": left = c == 0; break;
                    case "!=": left = c != 0; break;
                }
            }
            return left;
        }

        Object parseTerm() {
            Object left = parseFactor();
            while (peek("*") || peek("/") || peek("%")) {
                String op = next();
                double r = num(parseFactor());
                if ("*".equals(op)) left = num(left) * r;
                else if ("/".equals(op)) {
                    if (r == 0) throw new FormulaError("#DIV/0!");
                    left = num(left) / r;
                }
                else left = num(left) % r;
            }
            return left;
        }

        Object parseFactor() {
            skipWs();
            if (peek("(")) {
                next();
                Object v = parseExpression();
                skipWs();
                closeParenthesis();
                return v;
            }
            if (peek(")")) throw new FormulaError("#ERROR! 意外的右括号");
            if (peek("-")) { next(); return -num(parseFactor()); }
            if (peek("+")) { next(); return parseFactor(); }
            if (peek("\"")) {
                next();
                StringBuilder sb = new StringBuilder();
                while (pos < src.length() && !peek("\"")) sb.append(src.charAt(pos++));
                if (peek("\"")) next();
                return sb.toString();
            }
            if (peek("'")) {
                next();
                StringBuilder sb = new StringBuilder();
                while (pos < src.length() && !peek("'")) sb.append(src.charAt(pos++));
                if (peek("'")) next();
                return sb.toString();
            }
            // 数字 / 标识符（函数名或单元格引用或字段名）
            int start = pos;
            while (pos < src.length() && (Character.isLetterOrDigit(src.charAt(pos)) || src.charAt(pos)=='_' || src.charAt(pos)=='.')) pos++;
            if (start == pos) { pos++; return ""; }
            String token = src.substring(start, pos);
            skipWs();
            if (peek("(")) { // 函数调用
                next();
                List<Object> args = new ArrayList<>();
                skipWs();
                if (!peek(")")) {
                    do {
                        int argumentStart = pos;
                        Object value = parseExpression();
                        if ("COUNT".equalsIgnoreCase(token) && ctx.rows.isEmpty()
                                && isFieldReference(src.substring(argumentStart, pos).trim())) {
                            value = Collections.emptyList();
                        }
                        args.add(value);
                        skipWs();
                    } while (peek(",") && (next()!=null));
                }
                closeParenthesis();
                return callFunction(token, args);
            }
            return resolveToken(token);
        }

        private boolean isFieldReference(String token) {
            if (!token.matches("[\\p{L}_][\\p{L}\\p{N}_.]*") || token.matches("(?i)[A-Z]+[0-9]+")
                    || "TRUE".equalsIgnoreCase(token) || "FALSE".equalsIgnoreCase(token)) return false;
            return !token.equals("NaN") && !token.equals("Infinity");
        }

        private Object callFunction(String name, List<Object> args) {
            String fn = name.toUpperCase();
            switch (fn) {
                case "SUM": return aggregate(args, Agg.SUM);
                case "AVG": case "AVERAGE": return aggregate(args, Agg.AVG);
                case "COUNT": return aggregate(args, Agg.COUNT);
                case "MAX": return aggregate(args, Agg.MAX);
                case "MIN": return aggregate(args, Agg.MIN);
                case "IF":
                    boolean cond = args.size()>0 && toBool(args.get(0));
                    return cond ? (args.size()>1?args.get(1):"") : (args.size()>2?args.get(2):"");
                case "CONCAT":
                case "CAT": {
                    StringBuilder sb = new StringBuilder();
                    for (Object a : args) sb.append(str(a));
                    return sb.toString();
                }
                case "ROUND":
                    if (args.size()>=2) { double f = Math.pow(10, (int)num(args.get(1))); return Math.round(num(args.get(0))*f)/f; }
                    return args.isEmpty()?0:(double)Math.round(num(args.get(0)));
                case "ABS": return args.isEmpty()?0:Math.abs(num(args.get(0)));
                case "LEN": return args.isEmpty()?0:str(args.get(0)).length();
                case "INT": return args.isEmpty()?0:(long) num(args.get(0));
                case "MOD": return args.size()<2?0:num(args.get(0)) % num(args.get(1));
                case "AND": {
                    for (Object a : args) if (!toBool(a)) return false;
                    return true;
                }
                case "OR": {
                    for (Object a : args) if (toBool(a)) return true;
                    return false;
                }
                case "NOT": return args.isEmpty() || !toBool(args.get(0));
                case "IFNULL": case "NVL": case "IFERROR":
                    return args.isEmpty() || args.get(0) == null || str(args.get(0)).isEmpty()
                            ? (args.size()>1?args.get(1):"") : args.get(0);
                case "IFS":
                    for (int i = 0; i + 1 < args.size(); i += 2) {
                        if (toBool(args.get(i))) return args.get(i + 1);
                    }
                    return args.size() % 2 == 1 ? args.get(args.size() - 1) : "";
                case "LEFT": return slice(args, true);
                case "RIGHT": return slice(args, false);
                case "MID": {
                    String s = args.isEmpty() ? "" : str(args.get(0));
                    int start = args.size()>1 ? (int) num(args.get(1)) - 1 : 0;
                    int len = args.size()>2 ? (int) num(args.get(2)) : s.length();
                    if (start < 0) start = 0;
                    if (start >= s.length()) return "";
                    return s.substring(start, Math.min(s.length(), start + Math.max(len, 0)));
                }
                case "TRIM": return args.isEmpty()?"":str(args.get(0)).trim();
                case "UPPER": return args.isEmpty()?"":str(args.get(0)).toUpperCase();
                case "LOWER": return args.isEmpty()?"":str(args.get(0)).toLowerCase();
                case "SUBSTITUTE":
                    if (args.size()<3) return args.isEmpty()?"":str(args.get(0));
                    return str(args.get(0)).replace(str(args.get(1)), str(args.get(2)));
                case "TODAY": return new java.text.SimpleDateFormat("yyyy-MM-dd").format(new java.util.Date());
                case "NOW": return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new java.util.Date());
                case "YEAR": return datePart(args, java.util.Calendar.YEAR);
                case "MONTH": return datePart(args, java.util.Calendar.MONTH) + 1;
                case "DAY": return datePart(args, java.util.Calendar.DAY_OF_MONTH);
                case "DATEDIF": return dateDiff(args);
                case "SUMIF": return conditionalAgg(args, true);
                case "COUNTIF": return conditionalAgg(args, false);
                case "RANK": return rank(args);
                default:
                    String plugin = PLUGINS.get(fn);
                    if (plugin != null) {
                        String expr = plugin;
                        for (int i = 0; i < args.size(); i++) expr = expr.replace("$" + (i + 1), formulaLiteral(args.get(i)));
                        return FormulaEngine.eval(expr, ctx);
                    }
                    throw new FormulaError("#NAME? 未知函数 " + name);
            }
        }

        private String slice(List<Object> args, boolean left) {
            String s = args.isEmpty() ? "" : str(args.get(0));
            int n = args.size()>1 ? (int) num(args.get(1)) : 1;
            if (n <= 0 || s.isEmpty()) return "";
            if (n >= s.length()) return s;
            return left ? s.substring(0, n) : s.substring(s.length() - n);
        }

        private int datePart(List<Object> args, int field) {
            java.util.Calendar cal = java.util.Calendar.getInstance();
            cal.setTime(parseDate(args.isEmpty() ? null : args.get(0)));
            return cal.get(field);
        }

        private long dateDiff(List<Object> args) {
            if (args.size() < 2) return 0;
            long a = parseDate(args.get(0)).getTime();
            long b = parseDate(args.get(1)).getTime();
            String unit = args.size()>2 ? str(args.get(2)).toLowerCase() : "d";
            long days = Math.round((b - a) / 86400000.0);
            if ("m".equals(unit)) return Math.round(days / 30.0);
            if ("y".equals(unit)) return Math.round(days / 365.0);
            return days;
        }

        private java.util.Date parseDate(Object raw) {
            if (raw instanceof java.util.Date) return (java.util.Date) raw;
            String s = raw == null ? "" : str(raw).trim();
            if (s.length() >= 10) s = s.substring(0, 10);
            try { return new java.text.SimpleDateFormat("yyyy-MM-dd").parse(s); }
            catch (Exception e) { return new java.util.Date(); }
        }

        /** SUMIF(字段, 条件) 或 SUMIF(条件字段, 条件, 求和字段)；COUNTIF 只计数。 */
        private Object conditionalAgg(List<Object> args, boolean sum) {
            if (args.isEmpty()) return 0;
            String criteriaField;
            String criteria;
            String valueField;
            if (args.size() >= 3) {
                criteriaField = str(args.get(0));
                criteria = str(args.get(1));
                valueField = str(args.get(2));
            } else {
                criteriaField = str(args.get(0));
                criteria = args.size()>1 ? str(args.get(1)) : "";
                valueField = criteriaField;
            }
            double total = 0;
            int count = 0;
            for (Map<String, Object> row : ctx.rows) {
                if (!matchCriteria(row.get(criteriaField), criteria)) continue;
                count++;
                total += num(row.get(valueField));
            }
            return sum ? total : count;
        }

        private boolean matchCriteria(Object value, String criteria) {
            String c = criteria == null ? "" : criteria.trim();
            if (c.startsWith(">=")) return num(value) >= num(c.substring(2));
            if (c.startsWith("<=")) return num(value) <= num(c.substring(2));
            if (c.startsWith("<>") || c.startsWith("!=")) return !str(value).equals(c.substring(2).trim());
            if (c.startsWith(">")) return num(value) > num(c.substring(1));
            if (c.startsWith("<")) return num(value) < num(c.substring(1));
            if (c.startsWith("=")) c = c.substring(1);
            return str(value).equals(c);
        }

        private int rank(List<Object> args) {
            if (args.isEmpty()) return 0;
            double target = num(args.get(0));
            String field = args.size()>1 ? str(args.get(1)) : "";
            int better = 0;
            for (Map<String, Object> row : ctx.rows) {
                double v = field.isEmpty() ? num(row.values().stream().findFirst().orElse(0)) : num(row.get(field));
                if (v > target) better++;
            }
            return better + 1;
        }

        private enum Agg { SUM, AVG, COUNT, MAX, MIN }
        private Object aggregate(List<Object> args, Agg agg) {
            if (args.isEmpty()) return 0;
            Object first = args.get(0);
            List<Double> nums = new ArrayList<>();
            // 参数可能是：集合(List)、标量、字段名对应的列数据
            collectNumbers(first, nums);
            for (int i=1;i<args.size();i++) collectNumbers(args.get(i), nums);
            switch (agg) {
                case COUNT: return nums.size();
                case SUM: { double s=0; for(double n:nums) s+=n; return s; }
                case AVG: { if(nums.isEmpty()) return 0; double s=0; for(double n:nums) s+=n; return s/nums.size(); }
                case MAX: { if(nums.isEmpty()) return 0; double m=nums.get(0); for(double n:nums) m=Math.max(m,n); return m; }
                case MIN: { if(nums.isEmpty()) return 0; double m=nums.get(0); for(double n:nums) m=Math.min(m,n); return m; }
            }
            return 0;
        }

        private void collectNumbers(Object o, List<Double> out) {
            if (o == null) return;
            if (o instanceof Number) { out.add(((Number)o).doubleValue()); return; }
            if (o instanceof Collection) { for (Object x : (Collection<?>)o) collectNumbers(x, out); return; }
            String s = String.valueOf(o).trim();
            if (s.isEmpty() || "null".equalsIgnoreCase(s)) return;
            try { out.add(Double.parseDouble(s)); } catch (Exception ignored) {}
        }

        /** token 解析：单元格引用 / 数据集字段 / 常量 */
        private Object resolveToken(String token) {
            String t = token.toUpperCase();
            // 单元格引用 A1
            if (t.matches("[A-Z]+[0-9]+")) {
                Object v = ctx.cellValues.get(t);
                return v == null ? 0 : v;
            }
            if ("TRUE".equals(t)) return true;
            if ("FALSE".equals(t)) return false;
            // 数字
            try { return Double.parseDouble(token); } catch (Exception ignored) {}
            // 数据集字段：当前分组所有行的该字段值集合
            List<Object> col = new ArrayList<>();
            for (Map<String,Object> row : ctx.rows) {
                if (row.containsKey(token)) col.add(row.get(token));
            }
            if (!col.isEmpty()) return col;
            // 兜底：返回 0
            return 0;
        }

        private boolean peek(String s) { return src.regionMatches(pos, s, 0, s.length()); }
        private String next() { String s = src.substring(pos, pos+1); pos++; return s; }
        private void skipWs() { while (pos<src.length() && Character.isWhitespace(src.charAt(pos))) pos++; }
    }

    private static double num(Object o) {
        if (o instanceof Collection) {
            double s = 0;
            for (Object x : (Collection<?>) o) s += num(x);
            return s;
        }
        if (o instanceof Number) return ((Number)o).doubleValue();
        if (o instanceof Boolean) return ((Boolean)o)?1:0;
        if (o == null) return 0;
        try { return Double.parseDouble(String.valueOf(o).trim()); } catch (Exception e) { return 0; }
    }
    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }
    private static boolean toBool(Object o) {
        if (o instanceof Boolean) return (Boolean)o;
        if (o instanceof Number) return ((Number)o).doubleValue()!=0;
        return "true".equalsIgnoreCase(str(o)) || "1".equals(str(o)) || "yes".equalsIgnoreCase(str(o));
    }
    private static int compare(Object a, Object b) {
        if (a instanceof Number || b instanceof Number) return Double.compare(num(a), num(b));
        return str(a).compareTo(str(b));
    }
}
