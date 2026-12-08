package org.irkut.idea.science;

import org.junit.Test;
import java.io.StringWriter;
import java.nio.file.Files;
import java.util.List;
import static org.junit.Assert.*;

public class IrkutScientificExportTest {
    @Test public void csvPreservesSeriesLabelsAndGaps() throws Exception {
        var data = IrkutScientificData.parse("x,y\n1,2\n2,\n", ',');
        var series = IrkutScientificData.series(data, true, 0, List.of(1), false);
        var out = new StringWriter();
        IrkutScientificExport.writePoints(out, new IrkutScientificExport.Snapshot(series, List.of("a,\"b\""), "time"));
        assertEquals("series,x_axis,x,y,gap\r\n\"a,\"\"b\"\"\",\"time\",1.0,2.0,false\r\n\"a,\"\"b\"\"\",\"time\",,,true\r\n", out.toString());
    }

    @Test public void scalarPreservesNonFiniteResultsAndOptionalArgument() throws Exception {
        var out = new StringWriter();
        IrkutScientificExport.writeScalar(out, new IrkutScientificExport.Scalar("f", -1, null, Double.NaN));
        assertEquals("function,x,y,result\r\n\"f\",-1.0,,NaN\r\n", out.toString());
    }

    @Test public void textCellsDoNotBeginSpreadsheetFormulas() {
        assertEquals("\"' =1+1\"", IrkutScientificExport.csv(" =1+1"));
        assertEquals("\"normal\"", IrkutScientificExport.csv("normal"));
        assertEquals("\"'@x\"", IrkutScientificExport.csv("@x"));
    }

    @Test public void existingFileRequiresExplicitReplacement() throws Exception {
        var dir = Files.createTempDirectory("irkut-export-test-");
        var file = dir.resolve("out.csv");
        try {
            Files.writeString(file, "old");
            assertThrows(java.nio.file.FileAlreadyExistsException.class,
                    () -> IrkutScientificExport.writeFile(file, false, p -> Files.writeString(p, "new")));
            assertEquals("old", Files.readString(file));
            assertThrows(java.io.IOException.class, () -> IrkutScientificExport.writeFile(file, true, p -> {
                Files.writeString(p, "partial");
                throw new java.io.IOException("failure");
            }));
            assertEquals("old", Files.readString(file));
            IrkutScientificExport.writeFile(file, true, p -> Files.writeString(p, "new"));
            assertEquals("new", Files.readString(file));
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        }
    }
}
