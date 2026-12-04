package com.rbi.datasource;

import com.rbi.common.BizException;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 把结构化的多表关联配置编译成单条只读 SELECT。
 * 表名、别名、字段只允许标识符，关联方式只允许 INNER / LEFT，避免把这段配置变成任意 SQL 入口。
 */
public final class JoinSqlBuilder {

    private static final Pattern IDENT = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");

    private JoinSqlBuilder() {}

    public static String build(Map<String, Object> body) {
        if (body == null) throw new BizException("关联配置为空");
        String base = ident(body.get("base"), "主表");
        String alias = ident(body.get("alias"), "主表别名");
        LinkedHashSet<String> aliases = new LinkedHashSet<>();
        aliases.add(alias);

        StringBuilder from = new StringBuilder();
        from.append("FROM ").append(base).append(' ').append(alias);

        Object joinsObj = body.get("joins");
        if (joinsObj instanceof List) {
            List<?> joins = (List<?>) joinsObj;
            if (joins.size() > 6) throw new BizException("最多关联 6 张表");
            for (Object item : joins) {
                if (!(item instanceof Map)) throw new BizException("关联配置不正确");
                @SuppressWarnings("unchecked")
                Map<String, Object> j = (Map<String, Object>) item;
                String type = String.valueOf(j.get("type") == null ? "INNER" : j.get("type")).trim().toUpperCase(Locale.ROOT);
                if (!"INNER".equals(type) && !"LEFT".equals(type)) {
                    throw new BizException("只支持 INNER 或 LEFT JOIN");
                }
                String table = ident(j.get("table"), "关联表");
                String ja = ident(j.get("alias"), "关联别名");
                if (aliases.contains(ja)) throw new BizException("别名重复: " + ja);
                String left = qual(j.get("left"));
                String right = qual(j.get("right"));
                String la = left.substring(0, left.indexOf('.'));
                String ra = right.substring(0, right.indexOf('.'));
                boolean leftNew = la.equals(ja);
                boolean rightNew = ra.equals(ja);
                if (leftNew == rightNew) throw new BizException("关联条件需要一边是新表 " + ja);
                String known = leftNew ? ra : la;
                if (!aliases.contains(known)) throw new BizException("关联字段引用了尚未加入的表: " + known);
                aliases.add(ja);
                from.append('\n').append(type).append(" JOIN ").append(table).append(' ').append(ja)
                        .append(" ON ").append(left).append(" = ").append(right);
            }
        }

        Object colsObj = body.get("columns");
        if (!(colsObj instanceof List) || ((List<?>) colsObj).isEmpty()) {
            throw new BizException("请选择输出字段");
        }
        List<?> cols = (List<?>) colsObj;
        if (cols.size() > 40) throw new BizException("输出字段过多");

        StringBuilder select = new StringBuilder("SELECT ");
        Set<String> used = new HashSet<>();
        boolean first = true;
        for (Object c : cols) {
            String expr;
            String as;
            if (c instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> m = (Map<String, Object>) c;
                expr = qual(m.get("expr"));
                Object aliasObj = m.get("as");
                as = aliasObj == null || String.valueOf(aliasObj).isBlank()
                        ? expr.replace('.', '_')
                        : ident(aliasObj, "字段别名");
            } else {
                expr = qual(c);
                as = expr.replace('.', '_');
            }
            String ea = expr.substring(0, expr.indexOf('.'));
            if (!aliases.contains(ea)) throw new BizException("输出字段引用了未关联的表: " + ea);
            if (!used.add(as)) throw new BizException("输出字段重名: " + as);
            if (!first) select.append(", ");
            first = false;
            select.append(expr).append(" AS ").append(as);
        }
        return select.append('\n').append(from).toString();
    }

    private static String ident(Object raw, String label) {
        String s = raw == null ? "" : String.valueOf(raw).trim();
        if (!IDENT.matcher(s).matches()) throw new BizException(label + "不合法");
        return s;
    }

    private static String qual(Object raw) {
        String s = raw == null ? "" : String.valueOf(raw).trim();
        int dot = s.indexOf('.');
        if (dot <= 0 || dot != s.lastIndexOf('.')) throw new BizException("字段需写成 别名.列名");
        String a = s.substring(0, dot);
        String c = s.substring(dot + 1);
        if (!IDENT.matcher(a).matches() || !IDENT.matcher(c).matches()) {
            throw new BizException("字段不合法: " + s);
        }
        return a + "." + c;
    }
}
