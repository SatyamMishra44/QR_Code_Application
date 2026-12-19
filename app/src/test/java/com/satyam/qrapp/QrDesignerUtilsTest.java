package com.satyam.qrapp;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class QrDesignerUtilsTest {

    @Test
    public void calculatesWcagContrastRatioCorrectly() {
        double blackOnWhite = QrDesignerUtils.contrastRatio(0xFF000000, 0xFFFFFFFF);
        assertEquals(21.0, blackOnWhite, 0.05);
        assertFalse(QrDesignerUtils.isLowContrast(0xFF000000, 0xFFFFFFFF));
        assertFalse(QrDesignerUtils.isLowContrast(0xFF1D4ED8, 0xFFFFFFFF));

        // Light amber (#F59E0B) on white fails WCAG 4.5:1 threshold
        assertTrue(QrDesignerUtils.isLowContrast(0xFFF59E0B, 0xFFFFFFFF));
    }

    @Test
    public void evaluatesWorstCaseGradientContrast() {
        QrDesignerUtils.DesignConfig riskyGradient = new QrDesignerUtils.DesignConfig(
                0xFF0F172A,
                0xFFF59E0B,
                true,
                0xFFFFFFFF,
                QrDesignerUtils.DotStyle.DOTS,
                QrDesignerUtils.EyeStyle.CIRCLE,
                QrDesignerUtils.FrameStyle.BANNER,
                "Scan Me"
        );
        assertTrue(QrDesignerUtils.isLowContrast(riskyGradient));

        QrDesignerUtils.DesignConfig safeGradient = new QrDesignerUtils.DesignConfig(
                0xFF1D4ED8,
                0xFF0F766E,
                true,
                0xFFFFFFFF,
                QrDesignerUtils.DotStyle.ROUNDED,
                QrDesignerUtils.EyeStyle.ROUNDED,
                QrDesignerUtils.FrameStyle.BORDERED,
                "Scan Me"
        );
        assertFalse(QrDesignerUtils.isLowContrast(safeGradient));
    }

    @Test
    public void detectsFinderPatternsAccurately() {
        assertTrue(QrDesignerUtils.isInFinderPattern(0, 0, 25));
        assertTrue(QrDesignerUtils.isInFinderPattern(24, 0, 25));
        assertTrue(QrDesignerUtils.isInFinderPattern(0, 24, 25));
        assertFalse(QrDesignerUtils.isInFinderPattern(12, 12, 25));
        assertFalse(QrDesignerUtils.isInFinderPattern(24, 24, 25));
    }

    @Test
    public void generatesValidSvgWithEscapedLabel() {
        boolean[][] matrix = {
                {true, false},
                {false, true}
        };
        String svg = QrDesignerUtils.buildSvg(matrix, 0xFF1D4ED8, 0xFFFFFFFF, "Cafe & Wi-Fi <5G>");
        assertTrue(svg.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"));
        assertTrue(svg.contains("<svg xmlns=\"http://www.w3.org/2000/svg\""));
        assertTrue(svg.contains("fill=\"#1D4ED8\""));
        assertTrue(svg.contains("fill=\"#FFFFFF\""));
        assertTrue(svg.contains("Cafe &amp; Wi-Fi &lt;5G&gt;"));
        assertTrue(svg.contains("</svg>"));
    }

    @Test
    public void generatesCustomGradientDotsCircleEyeBannerSvg() {
        boolean[][] matrix = new boolean[21][21];
        matrix[10][10] = true;
        QrDesignerUtils.DesignConfig config = new QrDesignerUtils.DesignConfig(
                0xFF1D4ED8,
                0xFF0D9488,
                true,
                0xFFEFF6FF,
                QrDesignerUtils.DotStyle.DOTS,
                QrDesignerUtils.EyeStyle.CIRCLE,
                QrDesignerUtils.FrameStyle.BANNER,
                "Scan Menu"
        );
        String svg = QrDesignerUtils.buildSvg(matrix, config);
        assertTrue(svg.contains("<linearGradient id=\"qrGrad\""));
        assertTrue(svg.contains("<circle "));
        assertTrue(svg.contains("url(#qrGrad)"));
        assertTrue(svg.contains("fill=\"#EFF6FF\""));
        assertTrue(svg.contains("Scan Menu"));
    }
}
