package com.researchhub.uploads;

import org.junit.jupiter.api.Test;
import java.io.File;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class FileParserTest {

    @Test
    public void testGetMimeType() {
        assertEquals("image/png", FileParser.getMimeType(new File("image.png")));
        assertEquals("image/jpeg", FileParser.getMimeType(new File("photo.jpeg")));
        assertEquals("image/jpeg", FileParser.getMimeType(new File("photo.jpg")));
        assertEquals("application/pdf", FileParser.getMimeType(new File("report.pdf")));
        assertEquals("text/plain", FileParser.getMimeType(new File("notes.txt")));
        assertEquals("application/vnd.openxmlformats-officedocument.wordprocessingml.document", 
                     FileParser.getMimeType(new File("cv.docx")));
        assertEquals("application/octet-stream", FileParser.getMimeType(new File("binary.dat")));
    }
}
