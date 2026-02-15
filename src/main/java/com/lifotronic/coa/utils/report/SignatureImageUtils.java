package com.lifotronic.coa.utils.report;

import com.lifotronic.coa.common.exception.BusinessException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

public final class SignatureImageUtils {

    private SignatureImageUtils() {
    }

    /**
     * 裁剪png
     */
    public static byte[] processSignaturePngBytes(byte[] pngBytes) {
        if (pngBytes == null || pngBytes.length == 0) {
            throw new BusinessException("签名图片不能为空");
        }

        final BufferedImage src;
        try {
            src = ImageIO.read(new ByteArrayInputStream(pngBytes));
        } catch (Exception e) {
            throw new BusinessException("签名图片解析失败，请上传PNG格式图片");
        }
        if (src == null) {
            throw new BusinessException("签名图片解析失败，请上传PNG格式图片");
        }

        CropBox box = findContentBox(src);
        if (box == null) {
            throw new BusinessException("签名图片背景不符合要求，请上传透明底或白底PNG");
        }

        // 出血
        int padding = 1;
        int x = Math.max(0, box.minX - padding);
        int y = Math.max(0, box.minY - padding);
        int w = Math.min(src.getWidth() - x, (box.maxX - box.minX + 1) + padding * 2);
        int h = Math.min(src.getHeight() - y, (box.maxY - box.minY + 1) + padding * 2);

        if (w <= 0 || h <= 0) {
            throw new BusinessException("签名图片内容为空，请重新上传");
        }

        // 主要内容区域
        BufferedImage cropped = src.getSubimage(x, y, w, h);

        try (ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            ImageIO.write(cropped, "png", bos);
            return bos.toByteArray();
        } catch (Exception e) {
            throw new BusinessException("签名图片处理失败，请重试");
        }
    }

    /**
     * 找出非背景的边界
     */
    private static CropBox findContentBox(BufferedImage src) {
        boolean hasAlpha = src.getColorModel() != null && src.getColorModel().hasAlpha();
        boolean useAlphaAsContent = hasAlpha && hasAnyTransparentOrSemiTransparentPixel(src);

        int minX = src.getWidth();
        int minY = src.getHeight();
        int maxX = -1;
        int maxY = -1;

        int whiteThreshold = 245;
        int alphaThreshold = 10;

        for (int y = 0; y < src.getHeight(); y++) {
            for (int x = 0; x < src.getWidth(); x++) {
                int argb = src.getRGB(x, y);
                int a = (argb >>> 24) & 0xff;
                int r = (argb >>> 16) & 0xff;
                int g = (argb >>> 8) & 0xff;
                int b = argb & 0xff;

                boolean isContent;
                if (useAlphaAsContent) {
                    isContent = a > alphaThreshold;
                } else {
                    isContent = !(r >= whiteThreshold && g >= whiteThreshold && b >= whiteThreshold);
                }

                if (!isContent) {
                    continue;
                }
                if (x < minX) minX = x;
                if (y < minY) minY = y;
                if (x > maxX) maxX = x;
                if (y > maxY) maxY = y;
            }
        }

        if (maxX < 0 || maxY < 0) {
            return null;
        }
        return new CropBox(minX, minY, maxX, maxY);
    }

    /**
     * 检测透明像素
     */
    private static boolean hasAnyTransparentOrSemiTransparentPixel(BufferedImage src) {
        int stepX = Math.max(1, src.getWidth() / 50);
        int stepY = Math.max(1, src.getHeight() / 50);
        for (int y = 0; y < src.getHeight(); y += stepY) {
            for (int x = 0; x < src.getWidth(); x += stepX) {
                int argb = src.getRGB(x, y);
                int a = (argb >>> 24) & 0xff;
                if (a < 250) {
                    return true;
                }
            }
        }
        return false;
    }

    // 内容（非背景）的边界坐标
    private static class CropBox {
        private final int minX;
        private final int minY;
        private final int maxX;
        private final int maxY;

        private CropBox(int minX, int minY, int maxX, int maxY) {
            this.minX = minX;
            this.minY = minY;
            this.maxX = maxX;
            this.maxY = maxY;
        }
    }
}
