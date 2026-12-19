package com.satyam.qrapp;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Pure Java engine for the Custom QR Code Designer:
 * - Module shapes (Square, Rounded, Dots, Diamond)
 * - Finder eye styles (Square, Rounded, Circle)
 * - Single-color & diagonal gradient presets
 * - Background card themes & frame styles (Minimal, Bordered, Banner)
 * - WCAG 2.1 contrast calculation for scan reliability
 * - Faithful vector SVG export matching the chosen custom style
 */
public final class QrDesignerUtils {

    private static final double MIN_SAFE_CONTRAST_RATIO = 4.5;

    public enum DotStyle {
        SQUARE,
        ROUNDED,
        DOTS,
        DIAMOND
    }

    public enum EyeStyle {
        SQUARE,
        ROUNDED,
        CIRCLE
    }

    public enum FrameStyle {
        MINIMAL,
        BORDERED,
        BANNER
    }

    public static final class DesignConfig {
        public final int primaryColor;
        public final int secondaryColor;
        public final boolean useGradient;
        public final int backgroundColor;
        @NonNull
        public final DotStyle dotStyle;
        @NonNull
        public final EyeStyle eyeStyle;
        @NonNull
        public final FrameStyle frameStyle;
        @NonNull
        public final String labelText;

        public DesignConfig(
                int primaryColor,
                int secondaryColor,
                boolean useGradient,
                int backgroundColor,
                @NonNull DotStyle dotStyle,
                @NonNull EyeStyle eyeStyle,
                @NonNull FrameStyle frameStyle,
                @NonNull String labelText
        ) {
            this.primaryColor = primaryColor;
            this.secondaryColor = secondaryColor;
            this.useGradient = useGradient;
            this.backgroundColor = backgroundColor;
            this.dotStyle = dotStyle;
            this.eyeStyle = eyeStyle;
            this.frameStyle = frameStyle;
            this.labelText = labelText;
        }
    }

    private QrDesignerUtils() {
    }

    /**
     * Checks whether coordinate (x, y) lies inside one of the three 7x7 QR finder patterns.
     */
    public static boolean isInFinderPattern(int x, int y, int size) {
        boolean topLeft = x < 7 && y < 7;
        boolean topRight = x >= size - 7 && y < 7;
        boolean bottomLeft = x < 7 && y >= size - 7;
        return topLeft || topRight || bottomLeft;
    }

    /**
     * Computes WCAG 2.1 contrast ratio (1.0 to 21.0) between two ARGB colors.
     */
    public static double contrastRatio(int color1, int color2) {
        double lum1 = relativeLuminance(color1);
        double lum2 = relativeLuminance(color2);
        double lighter = Math.max(lum1, lum2);
        double darker = Math.min(lum1, lum2);
        return (lighter + 0.05) / (darker + 0.05);
    }

    /**
     * Evaluates the worst-case (lowest) contrast ratio between the foreground/gradient stops
     * and the card background.
     */
    public static double worstCaseContrastRatio(@NonNull DesignConfig config) {
        double primaryRatio = contrastRatio(config.primaryColor, config.backgroundColor);
        if (!config.useGradient) {
            return primaryRatio;
        }
        double secondaryRatio = contrastRatio(config.secondaryColor, config.backgroundColor);
        return Math.min(primaryRatio, secondaryRatio);
    }

    public static boolean isLowContrast(int foregroundColor, int backgroundColor) {
        return contrastRatio(foregroundColor, backgroundColor) < MIN_SAFE_CONTRAST_RATIO;
    }

    public static boolean isLowContrast(@NonNull DesignConfig config) {
        return worstCaseContrastRatio(config) < MIN_SAFE_CONTRAST_RATIO;
    }

    public static double relativeLuminance(int argbColor) {
        double r = linearize(((argbColor >> 16) & 0xFF) / 255.0);
        double g = linearize(((argbColor >> 8) & 0xFF) / 255.0);
        double b = linearize((argbColor & 0xFF) / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double linearize(double channel) {
        return channel <= 0.03928
                ? channel / 12.92
                : Math.pow((channel + 0.055) / 1.055, 2.4);
    }

    @NonNull
    public static String toHexRgb(int color) {
        return String.format(Locale.ROOT, "#%06X", (0xFFFFFF & color));
    }

    /**
     * Legacy helper kept for concise tests using default square style.
     */
    @NonNull
    public static String buildSvg(
            @NonNull boolean[][] modules,
            int foregroundColor,
            int backgroundColor,
            @Nullable String labelText
    ) {
        DesignConfig config = new DesignConfig(
                foregroundColor,
                foregroundColor,
                false,
                backgroundColor,
                DotStyle.SQUARE,
                EyeStyle.SQUARE,
                FrameStyle.MINIMAL,
                labelText != null ? labelText : ""
        );
        return buildSvg(modules, config);
    }

    /**
     * Generates a crisp, infinitely scalable SVG faithfully reproducing the custom
     * dot shape, finder eye style, gradient fill, background theme, and frame/label.
     */
    @NonNull
    public static String buildSvg(@NonNull boolean[][] modules, @NonNull DesignConfig config) {
        int rows = modules.length;
        int cols = rows > 0 ? modules[0].length : 0;
        int quietZone = 2;
        int moduleSize = 10;
        int outerPad = config.frameStyle == FrameStyle.MINIMAL ? 0 : 18;
        int qrWidth = (cols + quietZone * 2) * moduleSize;
        int qrHeight = (rows + quietZone * 2) * moduleSize;
        String label = config.labelText.trim();
        boolean hasLabel = !label.isEmpty();
        int labelSpace = hasLabel ? (config.frameStyle == FrameStyle.BANNER ? 76 : 64) : 0;

        int totalWidth = qrWidth + outerPad * 2;
        int totalHeight = qrHeight + outerPad * 2 + labelSpace;

        String fgHex = toHexRgb(config.primaryColor);
        String fg2Hex = toHexRgb(config.secondaryColor);
        String bgHex = toHexRgb(config.backgroundColor);
        String fillRef = config.useGradient ? "url(#qrGrad)" : fgHex;

        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append(String.format(
                Locale.ROOT,
                "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 %d %d\" width=\"%d\" height=\"%d\">\n",
                totalWidth, totalHeight, totalWidth, totalHeight
        ));

        if (config.useGradient) {
            sb.append("  <defs>\n");
            sb.append("    <linearGradient id=\"qrGrad\" x1=\"0%\" y1=\"0%\" x2=\"100%\" y2=\"100%\">\n");
            sb.append(String.format(Locale.ROOT, "      <stop offset=\"0%%\" stop-color=\"%s\"/>\n", fgHex));
            sb.append(String.format(Locale.ROOT, "      <stop offset=\"100%%\" stop-color=\"%s\"/>\n", fg2Hex));
            sb.append("    </linearGradient>\n");
            sb.append("  </defs>\n");
        }

        // Background card
        sb.append(String.format(
                Locale.ROOT,
                "  <rect width=\"%d\" height=\"%d\" rx=\"20\" fill=\"%s\"/>\n",
                totalWidth, totalHeight, bgHex
        ));

        if (config.frameStyle == FrameStyle.BORDERED) {
            sb.append(String.format(
                    Locale.ROOT,
                    "  <rect x=\"6\" y=\"6\" width=\"%d\" height=\"%d\" rx=\"16\" fill=\"none\" stroke=\"%s\" stroke-width=\"6\"/>\n",
                    totalWidth - 12, totalHeight - 12, fillRef
            ));
        }

        int offsetX = outerPad + quietZone * moduleSize;
        int offsetY = outerPad + quietZone * moduleSize;

        // Data modules (excluding the 3 finder patterns)
        sb.append(String.format(Locale.ROOT, "  <g fill=\"%s\">\n", fillRef));
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                if (!modules[y][x] || (rows == cols && rows >= 21 && isInFinderPattern(x, y, rows))) {
                    continue;
                }
                int px = offsetX + x * moduleSize;
                int py = offsetY + y * moduleSize;
                appendSvgModule(sb, px, py, moduleSize, config.dotStyle);
            }
        }
        sb.append("  </g>\n");

        // Styled 7x7 finder eyes (when matrix is a real QR grid)
        if (rows == cols && rows >= 21) {
            appendSvgFinderEye(sb, offsetX, offsetY, moduleSize, fillRef, bgHex, config.eyeStyle);
            appendSvgFinderEye(sb, offsetX + (cols - 7) * moduleSize, offsetY, moduleSize, fillRef, bgHex, config.eyeStyle);
            appendSvgFinderEye(sb, offsetX, offsetY + (rows - 7) * moduleSize, moduleSize, fillRef, bgHex, config.eyeStyle);
        }

        // Optional printable label
        if (hasLabel) {
            String escapedLabel = escapeXml(label);
            int textX = totalWidth / 2;
            if (config.frameStyle == FrameStyle.BANNER) {
                int bannerY = outerPad + qrHeight + 8;
                int bannerH = 52;
                int bannerX = outerPad + 10;
                int bannerW = totalWidth - bannerX * 2;
                sb.append(String.format(
                        Locale.ROOT,
                        "  <rect x=\"%d\" y=\"%d\" width=\"%d\" height=\"%d\" rx=\"14\" fill=\"%s\"/>\n",
                        bannerX, bannerY, bannerW, bannerH, fillRef
                ));
                sb.append(String.format(
                        Locale.ROOT,
                        "  <text x=\"%d\" y=\"%d\" text-anchor=\"middle\" font-family=\"sans-serif\" font-size=\"22\" font-weight=\"bold\" fill=\"#FFFFFF\">%s</text>\n",
                        textX, bannerY + 34, escapedLabel
                ));
            } else {
                int textY = outerPad + qrHeight + 36;
                sb.append(String.format(
                        Locale.ROOT,
                        "  <text x=\"%d\" y=\"%d\" text-anchor=\"middle\" font-family=\"sans-serif\" font-size=\"23\" font-weight=\"bold\" fill=\"%s\">%s</text>\n",
                        textX, textY, fillRef, escapedLabel
                ));
            }
        }

        sb.append("</svg>\n");
        return sb.toString();
    }

    private static void appendSvgModule(
            @NonNull StringBuilder sb,
            int px,
            int py,
            int size,
            @NonNull DotStyle style
    ) {
        switch (style) {
            case DOTS: {
                float cx = px + size / 2f;
                float cy = py + size / 2f;
                float r = size * 0.44f;
                sb.append(String.format(Locale.ROOT, "    <circle cx=\"%.1f\" cy=\"%.1f\" r=\"%.1f\"/>\n", cx, cy, r));
                break;
            }
            case ROUNDED: {
                float pad = size * 0.06f;
                float s = size - pad * 2f;
                sb.append(String.format(
                        Locale.ROOT,
                        "    <rect x=\"%.1f\" y=\"%.1f\" width=\"%.1f\" height=\"%.1f\" rx=\"%.1f\"/>\n",
                        px + pad, py + pad, s, s, size * 0.28f
                ));
                break;
            }
            case DIAMOND: {
                float cx = px + size / 2f;
                float cy = py + size / 2f;
                float half = size * 0.5f;
                sb.append(String.format(
                        Locale.ROOT,
                        "    <polygon points=\"%.1f,%.1f %.1f,%.1f %.1f,%.1f %.1f,%.1f\"/>\n",
                        cx, py + 0f,
                        px + size * 1f, cy,
                        cx, py + half * 2f,
                        px + 0f, cy
                ));
                break;
            }
            case SQUARE:
            default:
                sb.append(String.format(
                        Locale.ROOT,
                        "    <rect x=\"%d\" y=\"%d\" width=\"%d\" height=\"%d\"/>\n",
                        px, py, size, size
                ));
                break;
        }
    }

    private static void appendSvgFinderEye(
            @NonNull StringBuilder sb,
            int x,
            int y,
            int m,
            @NonNull String fillRef,
            @NonNull String bgHex,
            @NonNull EyeStyle eyeStyle
    ) {
        int outer = 7 * m;
        int innerCut = 5 * m;
        int core = 3 * m;

        if (eyeStyle == EyeStyle.CIRCLE) {
            float cx = x + outer / 2f;
            float cy = y + outer / 2f;
            sb.append(String.format(Locale.ROOT, "  <circle cx=\"%.1f\" cy=\"%.1f\" r=\"%.1f\" fill=\"%s\"/>\n", cx, cy, outer / 2f, fillRef));
            sb.append(String.format(Locale.ROOT, "  <circle cx=\"%.1f\" cy=\"%.1f\" r=\"%.1f\" fill=\"%s\"/>\n", cx, cy, innerCut / 2f, bgHex));
            sb.append(String.format(Locale.ROOT, "  <circle cx=\"%.1f\" cy=\"%.1f\" r=\"%.1f\" fill=\"%s\"/>\n", cx, cy, core / 2f, fillRef));
        } else {
            int outerRx = eyeStyle == EyeStyle.ROUNDED ? (int) (m * 1.8f) : 0;
            int cutRx = eyeStyle == EyeStyle.ROUNDED ? (int) (m * 1.2f) : 0;
            int coreRx = eyeStyle == EyeStyle.ROUNDED ? (int) (m * 0.9f) : 0;
            sb.append(String.format(Locale.ROOT, "  <rect x=\"%d\" y=\"%d\" width=\"%d\" height=\"%d\" rx=\"%d\" fill=\"%s\"/>\n", x, y, outer, outer, outerRx, fillRef));
            sb.append(String.format(Locale.ROOT, "  <rect x=\"%d\" y=\"%d\" width=\"%d\" height=\"%d\" rx=\"%d\" fill=\"%s\"/>\n", x + m, y + m, innerCut, innerCut, cutRx, bgHex));
            sb.append(String.format(Locale.ROOT, "  <rect x=\"%d\" y=\"%d\" width=\"%d\" height=\"%d\" rx=\"%d\" fill=\"%s\"/>\n", x + 2 * m, y + 2 * m, core, core, coreRx, fillRef));
        }
    }

    @NonNull
    public static String escapeXml(@NonNull String input) {
        return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
