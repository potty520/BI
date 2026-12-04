package com.rbi.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.rbi.common.BizException;
import com.rbi.common.R;
import com.rbi.config.PluginLoader;
import com.rbi.entity.Favorite;
import com.rbi.entity.Notice;
import com.rbi.entity.Plugin;
import com.rbi.entity.Todo;
import com.rbi.mapper.FavoriteMapper;
import com.rbi.mapper.NoticeMapper;
import com.rbi.mapper.PluginMapper;
import com.rbi.mapper.TodoMapper;
import com.rbi.security.AuthContext;
import com.rbi.security.RequireRole;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PortalController {

    private final NoticeMapper noticeMapper;
    private final TodoMapper todoMapper;
    private final FavoriteMapper favoriteMapper;
    private final PluginMapper pluginMapper;
    private final PluginLoader pluginLoader;

    @GetMapping("/portal/notices")
    public R<?> notices() {
        return R.ok(noticeMapper.selectList(new LambdaQueryWrapper<Notice>().orderByDesc(Notice::getId)));
    }

    @PostMapping("/portal/notices")
    @RequireRole("ADMIN")
    public R<?> saveNotice(@RequestBody Notice notice) {
        if (notice.getCreateTime() == null) notice.setCreateTime(new Date());
        if (notice.getId() == null) noticeMapper.insert(notice);
        else noticeMapper.updateById(notice);
        return R.ok(notice);
    }

    @GetMapping("/portal/todos")
    public R<?> todos() {
        Long userId = AuthContext.require().getUserId();
        return R.ok(todoMapper.selectList(new LambdaQueryWrapper<Todo>()
                .eq(Todo::getUserId, userId).orderByDesc(Todo::getId)));
    }

    @PostMapping("/portal/todos")
    public R<?> saveTodo(@RequestBody Todo todo) {
        todo.setUserId(AuthContext.require().getUserId());
        if (todo.getStatus() == null) todo.setStatus("open");
        if (todo.getCreateTime() == null) todo.setCreateTime(new Date());
        todoMapper.insert(todo);
        return R.ok(todo);
    }

    @PostMapping("/portal/todos/{id}/done")
    public R<?> doneTodo(@PathVariable Long id) {
        Todo todo = todoMapper.selectById(id);
        if (todo == null) throw new BizException("待办不存在");
        if (!AuthContext.require().getUserId().equals(todo.getUserId())) throw new BizException(403, "只能处理自己的待办");
        todo.setStatus("done");
        todoMapper.updateById(todo);
        return R.ok(todo);
    }

    @GetMapping("/portal/favorites")
    public R<?> favorites() {
        Long userId = AuthContext.require().getUserId();
        return R.ok(favoriteMapper.selectList(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, userId).orderByDesc(Favorite::getId)));
    }

    @PostMapping("/portal/favorites")
    public R<?> saveFavorite(@RequestBody Favorite favorite) {
        favorite.setUserId(AuthContext.require().getUserId());
        favorite.setCreateTime(new Date());
        favoriteMapper.insert(favorite);
        return R.ok(favorite);
    }

    @DeleteMapping("/portal/favorites/{id}")
    public R<?> deleteFavorite(@PathVariable Long id) {
        Favorite favorite = favoriteMapper.selectById(id);
        if (favorite != null && AuthContext.require().getUserId().equals(favorite.getUserId())) {
            favoriteMapper.deleteById(id);
        }
        return R.ok();
    }

    @GetMapping("/plugins")
    public R<?> plugins() {
        return R.ok(pluginMapper.selectList(null));
    }

    @PostMapping("/plugins")
    @RequireRole("ADMIN")
    public R<?> savePlugin(@RequestBody Plugin plugin) {
        if (plugin.getName() == null || !plugin.getName().matches("[A-Za-z_][A-Za-z0-9_]*")) {
            throw new BizException("函数名只能是字母数字下划线");
        }
        if (plugin.getBody() == null || plugin.getBody().length() > 400) throw new BizException("函数模板过长");
        plugin.setName(plugin.getName().toUpperCase());
        if (plugin.getEnabled() == null) plugin.setEnabled(1);
        if (plugin.getId() == null) pluginMapper.insert(plugin);
        else pluginMapper.updateById(plugin);
        pluginLoader.reload();
        return R.ok(plugin);
    }

    @GetMapping(value = "/barcode", produces = MediaType.IMAGE_PNG_VALUE)
    public byte[] barcode(@RequestParam String text, @RequestParam(defaultValue = "qr") String type) {
        if (text == null || text.isBlank() || text.length() > 200) throw new BizException("条码内容不合法");
        try {
            BarcodeFormat format = "code128".equalsIgnoreCase(type) ? BarcodeFormat.CODE_128 : BarcodeFormat.QR_CODE;
            int width = format == BarcodeFormat.CODE_128 ? 320 : 180;
            int height = format == BarcodeFormat.CODE_128 ? 90 : 180;
            BitMatrix matrix = new MultiFormatWriter().encode(text, format, width, height);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return out.toByteArray();
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("条码生成失败");
        }
    }

    /** 把 Excel 第一个工作表读成设计器单元格，合并区域写成 colspan / rowspan。 */
    @PostMapping("/reports/import-layout")
    @RequireRole({"ADMIN", "ANALYST"})
    public R<?> importLayout(@RequestParam("file") MultipartFile file) {
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook(file.getInputStream())) {
            org.apache.poi.ss.usermodel.Sheet sheet = wb.getSheetAt(0);
            List<Map<String, Object>> cells = new ArrayList<>();
            int maxCol = 1;
            int maxRow = Math.max(sheet.getLastRowNum() + 1, 1);
            for (int r = 0; r <= sheet.getLastRowNum(); r++) {
                org.apache.poi.ss.usermodel.Row row = sheet.getRow(r);
                if (row == null) continue;
                maxCol = Math.max(maxCol, row.getLastCellNum());
                for (int c = 0; c < row.getLastCellNum(); c++) {
                    org.apache.poi.ss.usermodel.Cell cell = row.getCell(c);
                    if (cell == null) continue;
                    String text = cell.toString().trim();
                    if (text.isEmpty()) continue;
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("ref", colName(c) + (r + 1));
                    item.put("type", "text");
                    item.put("value", text);
                    item.put("expand", "none");
                    cells.add(item);
                }
            }
            for (int i = 0; i < sheet.getNumMergedRegions(); i++) {
                org.apache.poi.ss.util.CellRangeAddress region = sheet.getMergedRegion(i);
                String ref = colName(region.getFirstColumn()) + (region.getFirstRow() + 1);
                for (Map<String, Object> cell : cells) {
                    if (!ref.equals(cell.get("ref"))) continue;
                    Map<String, Object> style = new LinkedHashMap<>();
                    style.put("colspan", region.getLastColumn() - region.getFirstColumn() + 1);
                    style.put("rowspan", region.getLastRow() - region.getFirstRow() + 1);
                    cell.put("style", style);
                }
            }
            Map<String, Object> layout = new LinkedHashMap<>();
            layout.put("cols", Math.max(maxCol, 1));
            layout.put("rows", maxRow);
            layout.put("cells", cells);
            layout.put("headerRows", 1);
            layout.put("pageSize", 20);
            return R.ok(layout);
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("Excel 模板导入失败: " + e.getMessage());
        }
    }

    private String colName(int index) {
        StringBuilder sb = new StringBuilder();
        int n = index;
        do {
            sb.insert(0, (char) ('A' + n % 26));
            n = n / 26 - 1;
        } while (n >= 0);
        return sb.toString();
    }
}
