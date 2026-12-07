package com.jiugeng.erp.customer;

import com.jiugeng.erp.catalogmedia.CatalogExportImages;
import java.io.*;
import java.util.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

@Service
class ReplenishmentExport {
    private final CatalogExportImages images;
    ReplenishmentExport(CatalogExportImages images){this.images=images;}
    byte[] export(ReplenishmentTypes.View plan,boolean needed){
        try(var book=new XSSFWorkbook();var out=new ByteArrayOutputStream()){
            var sheet=book.createSheet("备货计划");var d=plan.details();
            sheet.createRow(0).createCell(0).setCellValue(d.name());
            sheet.createRow(1).createCell(0).setCellValue("客户："+plan.customerName()+"  店铺/站点："+d.market()+"  计划日期："+d.planDate()+"  备货月数："+d.months());
            sheet.createRow(2).createCell(0).setCellValue("备注："+d.remark());
            String[] headers={"图片","商品名称","客户SKU","单位","月销数量","FBA库存","AWD库存","备货月数","建议数量","备货数量","箱数","标签编码","备注"};
            var heading=book.createCellStyle();var font=book.createFont();font.setBold(true);font.setColor(IndexedColors.WHITE.getIndex());heading.setFont(font);heading.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());heading.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            var cellStyle=book.createCellStyle();cellStyle.setWrapText(true);cellStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            var head=sheet.createRow(3);for(int i=0;i<headers.length;i++){head.createCell(i).setCellValue(headers[i]);head.getCell(i).setCellStyle(heading);sheet.setColumnWidth(i,(i==1||i==12?36:18)*256);}
            var drawing=sheet.createDrawingPatriarch();var totals=new LinkedHashMap<String,Long>();var imageCache=new HashMap<String,Optional<byte[]>>();int index=4;
            for(var line:d.items()){
                if(needed&&line.quantity()==0)continue;
                var row=sheet.createRow(index++);row.setHeightInPoints(60);var p=line.product();
                Object[] values={"暂无图片",p.name(),p.sku(),p.unit(),line.monthlySales(),line.fbaStock(),line.awdStock(),d.months(),line.suggestedQuantity(),line.quantity(),line.cartons()==null?"":line.cartons(),Objects.toString(p.labelCode(),""),line.remark()};
                for(int i=0;i<values.length;i++){var cell=row.createCell(i);if(values[i] instanceof Number n)cell.setCellValue(n.doubleValue());else cell.setCellValue(String.valueOf(values[i]));cell.setCellStyle(cellStyle);}
                var data=imageCache.computeIfAbsent(Objects.toString(p.imageId(),"")+Objects.toString(p.imageUrl(),""),k->images.thumbnail(p.imageId(),p.imageUrl()));
                if(data.isPresent()){
                    try{var decoded=javax.imageio.ImageIO.read(new ByteArrayInputStream(data.get()));if(decoded!=null){var png=new ByteArrayOutputStream();javax.imageio.ImageIO.write(decoded,"png",png);var anchor=book.getCreationHelper().createClientAnchor();anchor.setCol1(0);anchor.setCol2(1);anchor.setRow1(row.getRowNum());anchor.setRow2(row.getRowNum()+1);anchor.setAnchorType(ClientAnchor.AnchorType.MOVE_DONT_RESIZE);drawing.createPicture(anchor,book.addPicture(png.toByteArray(),Workbook.PICTURE_TYPE_PNG));row.getCell(0).setBlank();}}catch(IOException e){row.getCell(0).setCellValue("图片暂不可用");}
                }else if(p.imageId()!=null||p.imageUrl()!=null)row.getCell(0).setCellValue("图片暂不可用");
                totals.merge(p.unit(),line.quantity(),Long::sum);
            }
            sheet.createRow(index).createCell(0).setCellValue("备货合计："+totals.entrySet().stream().map(e->e.getValue()+" "+e.getKey()).collect(java.util.stream.Collectors.joining(" / ")));
            sheet.createFreezePane(4,4);sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(3,Math.max(3,index-1),0,12));book.write(out);return out.toByteArray();
        }catch(IOException e){throw new CustomerException(500,"PLAN_EXPORT_FAILED","导出失败，请重试");}
    }
}
