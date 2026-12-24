package com.example

import android.util.Xml
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
class ExcelMatcherEngineTest {

  @Test
  fun parseCsv_andCompare_categorizesAllFourStatusesAccurately() {
    val csv1 =
      """
      CODE,HEIGHTX,ITEM,WIDTHX,IPO,LOT,BLOCKNAME,AREA,Names,TYPE,Qty,PALLET NO
      20319640,150,D,600,446,L7 A,OP18,0.09,"GODREJ EWS",SEC,1,10-L
      20319641,200,EB,600,446,L7 A,OP19,0.12,"GODREJ EWS",SEC,1,10-L
      20319642,150,D,600,446,L 1,P1,0.09,"GODREJ EWS",SEC,2,2-M
      """.trimIndent()

    val csv2 =
      """
      CODE,HEIGHTX,ITEM,WIDTHX,IPO,LOT,BLOCKNAME,AREA,Names,TYPE,Qty,PALLET NO
      20319640,150.0,d,600,446,L7  A,op18,0.090,"GODREJ EWS",SEC,1.0,10-L
      20319641,200,EB,600,446,L 1,OP19,0.12,"GODREJ EWS",SEC,1,13-L
      20319699,180,D,500,446,L2,A1,0.09,"GODREJ EWS",SEC,1,5-S
      """.trimIndent()

    val sheet1 =
      ExcelParser.parseStream(
        ByteArrayInputStream(csv1.toByteArray(StandardCharsets.UTF_8)),
        "file1://master.csv",
        "master.csv",
        FileFormat.CSV,
      )
    val sheet2 =
      ExcelParser.parseStream(
        ByteArrayInputStream(csv2.toByteArray(StandardCharsets.UTF_8)),
        "file2://scan.csv",
        "scan.csv",
        FileFormat.CSV,
      )

    val report = MatchingEngine.compare(sheet1, sheet2, MatchConfig())

    assertEquals(4, report.summary.totalRows)
    assertEquals(1, report.summary.matchedCount)
    assertEquals(1, report.summary.mismatchedCount)
    assertEquals(1, report.summary.missingCount)
    assertEquals(1, report.summary.extraCount)

    val mismatchRow = report.results.first { it.status == MatchStatus.MISMATCH }
    assertEquals("20319641", mismatchRow.code)
    assertEquals(2, mismatchRow.diffs.size)
    assertEquals("L7 A -> L 1", mismatchRow.diffMap[ExcelColumn.LOT]?.formatted()?.substringAfter(": "))
    assertEquals("10-L -> 13-L", mismatchRow.diffMap[ExcelColumn.PALLET_NO]?.formatted()?.substringAfter(": "))
  }

  @Test
  fun compare_specificColumns_ignoresUnselectedDifferences() {
    val csv1 =
      """
      CODE,HEIGHTX,ITEM,WIDTHX,IPO,LOT,BLOCKNAME,AREA,Names,TYPE,Qty,PALLET NO
      20319640,150,D,600,446,L7 A,OP18,0.09,GODREJ EWS,SEC,1,10-L
      """.trimIndent()
    val csv2 =
      """
      CODE,HEIGHTX,ITEM,WIDTHX,IPO,LOT,BLOCKNAME,AREA,Names,TYPE,Qty,PALLET NO
      20319640,150,D,600,446,L 9,OP18,0.09,GODREJ EWS,SEC,1,99-Z
      """.trimIndent()

    val s1 = ExcelParser.parseStream(ByteArrayInputStream(csv1.toByteArray()), "1", "f1.csv", FileFormat.CSV)
    val s2 = ExcelParser.parseStream(ByteArrayInputStream(csv2.toByteArray()), "2", "f2.csv", FileFormat.CSV)

    val config =
      MatchConfig(
        matchAllColumns = false,
        selectedColumns = setOf(ExcelColumn.HEIGHTX, ExcelColumn.WIDTHX, ExcelColumn.BLOCKNAME),
      )

    val report = MatchingEngine.compare(s1, s2, config)
    assertEquals(1, report.summary.matchedCount)
    assertEquals(0, report.summary.mismatchedCount)
  }

  @Test
  fun compare_duplicateCodes_pairsInDeterministicOrder() {
    val csv1 =
      """
      CODE,HEIGHTX,ITEM,WIDTHX,IPO,LOT,BLOCKNAME,AREA,Names,TYPE,Qty,PALLET NO
      20319640,150,D,600,446,L1,OP18,0.09,GODREJ,SEC,1,1-L
      20319640,150,D,600,446,L2,OP18,0.09,GODREJ,SEC,1,2-L
      """.trimIndent()
    val csv2 =
      """
      CODE,HEIGHTX,ITEM,WIDTHX,IPO,LOT,BLOCKNAME,AREA,Names,TYPE,Qty,PALLET NO
      20319640,150,D,600,446,L1,OP18,0.09,GODREJ,SEC,1,1-L
      """.trimIndent()

    val s1 = ExcelParser.parseStream(ByteArrayInputStream(csv1.toByteArray()), "1", "f1.csv", FileFormat.CSV)
    val s2 = ExcelParser.parseStream(ByteArrayInputStream(csv2.toByteArray()), "2", "f2.csv", FileFormat.CSV)

    val report = MatchingEngine.compare(s1, s2, MatchConfig())
    assertEquals(1, s1.duplicateCodeCount)
    assertEquals(1, report.summary.matchedCount)
    assertEquals(1, report.summary.missingCount)
  }

  @Test
  fun exportXlsxReport_producesValidFiveSheetXmlAndRoundTripsDataSheet() {
    val csv1 =
      """
      CODE,HEIGHTX,ITEM,WIDTHX,IPO,LOT,BLOCKNAME,AREA,Names,TYPE,Qty,PALLET NO
      20319640,150,D,600,446,L7 A,OP18,0.09,GODREJ EWS,SEC,1,10-L
      20319641,200,EB,600,446,L7 A,OP19,0.12,GODREJ EWS,SEC,1,10-L
      20319642,180,D,550,446,L3,A1,0.10,GODREJ EWS,SEC,1,4-S
      """.trimIndent()
    val csv2 =
      """
      CODE,HEIGHTX,ITEM,WIDTHX,IPO,LOT,BLOCKNAME,AREA,Names,TYPE,Qty,PALLET NO
      20319640,150,D,600,446,L7 A,OP18,0.09,GODREJ EWS,SEC,1,10-L
      20319641,200,EB,600,446,L 1,OP19,0.12,GODREJ EWS,SEC,1,13-L
      20319699,160,D,600,446,L5,C1,0.09,GODREJ EWS,SEC,1,2-M
      """.trimIndent()

    val s1 = ExcelParser.parseStream(ByteArrayInputStream(csv1.toByteArray()), "1", "f1.csv", FileFormat.CSV)
    val s2 = ExcelParser.parseStream(ByteArrayInputStream(csv2.toByteArray()), "2", "f2.csv", FileFormat.CSV)
    val report = MatchingEngine.compare(s1, s2, MatchConfig())

    val out = ByteArrayOutputStream()
    XlsxReportWriter.writeWorkbook(report, out)
    val bytes = out.toByteArray()

    val entries = LinkedHashMap<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
      var entry = zip.nextEntry
      while (entry != null) {
        entries[entry.name] = zip.readBytes()
        entry = zip.nextEntry
      }
    }

    assertTrue(entries.containsKey("[Content_Types].xml"))
    assertTrue(entries.containsKey("xl/workbook.xml"))
    assertTrue(entries.containsKey("xl/styles.xml"))
    assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
    assertTrue(entries.containsKey("xl/worksheets/sheet2.xml"))
    assertTrue(entries.containsKey("xl/worksheets/sheet3.xml"))
    assertTrue(entries.containsKey("xl/worksheets/sheet4.xml"))
    assertTrue(entries.containsKey("xl/worksheets/sheet5.xml"))

    // Verify EVERY XML entry in the generated .xlsx is strictly well-formed
    for ((name, xmlBytes) in entries) {
      if (name.endsWith(".xml") || name.endsWith(".rels")) {
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), StandardCharsets.UTF_8.name())
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
          // walk entire document to ensure well-formed XML
        }
      }
    }

    val workbookXml = entries.getValue("xl/workbook.xml").toString(StandardCharsets.UTF_8)
    assertTrue(workbookXml.contains("Summary"))
    assertTrue(workbookXml.contains("Matched"))
    assertTrue(workbookXml.contains("Mismatched"))
    assertTrue(workbookXml.contains("Missing_in_File2"))
    assertTrue(workbookXml.contains("Extra_in_File2"))

    val mismatchSheetXml = entries.getValue("xl/worksheets/sheet3.xml").toString(StandardCharsets.UTF_8)
    assertTrue(mismatchSheetXml.contains("L7 A -&gt; L 1"))
    assertTrue(mismatchSheetXml.contains("10-L -&gt; 13-L"))

    // Round-trip parse the exported Matched sheet (sheet2.xml) via our own ExcelParser
    val singleSheetXlsx = ByteArrayOutputStream()
    ZipOutputStream(singleSheetXlsx).use { z ->
      z.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
      z.write(entries.getValue("xl/worksheets/sheet2.xml"))
      z.closeEntry()
    }
    val parsedMatched =
      ExcelParser.parseStream(
        ByteArrayInputStream(singleSheetXlsx.toByteArray()),
        "test://matched.xlsx",
        "matched.xlsx",
        FileFormat.XLSX,
      )
    assertEquals(1, parsedMatched.rowCount)
    assertEquals("20319640", parsedMatched.rows[0].code)
    assertEquals("10-L", parsedMatched.rows[0].valueOf(ExcelColumn.PALLET_NO))
    assertEquals("GODREJ EWS", parsedMatched.rows[0].valueOf(ExcelColumn.NAMES))
  }
}
