package io.github.matan37.jitterhunter.chart;

import io.github.matan37.jitterhunter.Sample;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SvgChartTest {

    private final SvgChart chart = new SvgChart(ZoneId.of("UTC"));

    /** 60 min at 2 ms, with silent gaps of the given lengths starting at the given seconds. */
    private static List<Sample> recording(int[][] gaps) {
        List<Sample> s = new ArrayList<>();
        for (int sec = 0; sec < 3600; sec++) {
            boolean silent = false;
            for (int[] g : gaps) if (sec >= g[0] && sec < g[0] + g[1]) silent = true;
            if (!silent) s.add(new Sample(sec * 1000L, 2.0));
        }
        return s;
    }

    private static Document parse(String svg) throws Exception {
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new InputSource(new StringReader(svg)));
    }

    @Test
    void outputIsValidSvg() throws Exception {
        Document doc = parse(chart.render(recording(new int[][]{})));
        assertEquals("svg", doc.getDocumentElement().getTagName());
    }

    @Test
    void oneRedBandPerBlackout() throws Exception {
        Document doc = parse(chart.render(recording(new int[][]{{600, 6}, {2400, 9}})));
        int bands = 0;
        var rects = doc.getElementsByTagName("rect");
        for (int i = 0; i < rects.getLength(); i++) {
            if ("band".equals(((org.w3c.dom.Element) rects.item(i)).getAttribute("class"))) bands++;
        }
        assertEquals(2, bands);
    }

    @Test
    void blackoutsCloseTogetherShareOneLabel() {
        String svg = chart.render(recording(new int[][]{{600, 6}, {640, 3}, {680, 9}}));
        assertTrue(svg.contains("3 blackouts, up to"), svg);
    }

    @Test
    void cleanRecordingHasNoBandsOrLabels() {
        String svg = chart.render(recording(new int[][]{}));
        assertFalse(svg.contains("class=\"band\""));
        assertFalse(svg.contains("class=\"mark\""));
        assertTrue(svg.contains("0 lag episodes"));
    }
}
