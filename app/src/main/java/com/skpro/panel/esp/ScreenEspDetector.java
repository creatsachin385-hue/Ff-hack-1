package com.skpro.panel.esp;

import android.graphics.Color;

import java.util.ArrayList;
import java.util.List;

/**
 * Frame analyzer for the screen-read engine. Input: one RGBA byte
 * frame from ScreenCaptureHolder. Output: target boxes in full-frame
 * pixel coordinates, found purely from visible pixels.
 *
 * Pipeline: downsample grid -> HSV threshold (config ranges, hue wrap
 * supported) -> connected-component labeling (BFS) -> blob filters
 * (area, aspect) -> close-blob merge -> confidence score. Everything
 * is allocation-conscious (reused per-call buffers); still, the caller
 * drives cadence (config.detectionHz) on its own worker thread.
 *
 * The detector only reports what it sees in the captured frame —
 * it cannot know about enemies outside the visible screen, and the
 * SCREEN source tag must stay attached to every target it emits.
 */
public final class ScreenEspDetector {

    private static final float MERGE_EPS = 0.001f;

    // Per-thread reusable HSV scratch
    private final float[] hsv = new float[3];

    public ScreenEspDetector() { }

    /**
     * Analyzes one frame. Returns boxes in frame pixel coordinates.
     * Never returns null; empty list = nothing found this frame.
     */
    public List<EspTarget> detect(ScreenCaptureHolder.Frame frame,
                                  EspConfig config) {
        final List<EspTarget> out = new ArrayList<EspTarget>();
        if (frame == null || frame.rgba == null
                || frame.width < 8 || frame.height < 8) {
            return out;
        }

        final int step = Math.max(1, config.sampleStep);
        final int gw = frame.width / step;
        final int gh = frame.height / step;
        if (gw < 2 || gh < 2) return out;

        final byte[] px = frame.rgba;
        final int rowStride = px.length / frame.height; // bytes per row
        final int pixelStride = 4;                      // RGBA_8888

        // Build mask + keep per-cell color strength for confidence.
        final boolean[] mask = new boolean[gw * gh];
        final float[] strength = new float[gw * gh];

        for (int gy = 0; gy < gh; gy++) {
            final int rowBase = gy * step * rowStride;
            for (int gx = 0; gx < gw; gx++) {
                final int base = rowBase + gx * step * pixelStride;
                if (base + 2 >= px.length) continue;
                final int r = px[base] & 0xFF;
                final int g = px[base + 1] & 0xFF;
                final int b = px[base + 2] & 0xFF;

                Color.RGBToHSV(r, g, b, hsv);
                final float h = hsv[0];
                final float s = hsv[1];
                final float v = hsv[2];

                if (!inRanges(config, h, s, v)) continue;

                final int idx = gy * gw + gx;
                mask[idx] = true;
                // Strength: how strongly saturation+value confirm color
                float str = 0.5f * clamp01((s - 0.2f) / 0.8f)
                          + 0.5f * clamp01((v - 0.2f) / 0.8f);
                strength[idx] = str;
            }
        }

        // Connected components (4-neighbour BFS) over the mask.
        final int[] label = new int[gw * gh];
        final int[] queue = new int[gw * gh];
        int nextLabel = 0;

        final List<int[]> blobs = new ArrayList<int[]>(); // per blob stats

        for (int i = 0; i < mask.length; i++) {
            if (!mask[i] || label[i] != 0) continue;
            nextLabel++;
            int head = 0, tail = 0;
            queue[tail++] = i;
            label[i] = nextLabel;

            int area = 0;
            int minX = Integer.MAX_VALUE, maxX = -1;
            int minY = Integer.MAX_VALUE, maxY = -1;
            float strSum = 0f;

            while (head < tail) {
                final int cur = queue[head++];
                final int cx = cur % gw;
                final int cy = cur / gw;
                area++;
                strSum += strength[cur];
                if (cx < minX) minX = cx;
                if (cx > maxX) maxX = cx;
                if (cy < minY) minY = cy;
                if (cy > maxY) maxY = cy;

                // 4-neighbours
                if (cx > 0 && mask[cur - 1] && label[cur - 1] == 0) {
                    label[cur - 1] = nextLabel; queue[tail++] = cur - 1;
                }
                if (cx < gw - 1 && mask[cur + 1] && label[cur + 1] == 0) {
                    label[cur + 1] = nextLabel; queue[tail++] = cur + 1;
                }
                if (cy > 0 && mask[cur - gw] && label[cur - gw] == 0) {
                    label[cur - gw] = nextLabel; queue[tail++] = cur - gw;
                }
                if (cy < gh - 1 && mask[cur + gw] && label[cur + gw] == 0) {
                    label[cur + gw] = nextLabel; queue[tail++] = cur + gw;
                }
            }

            if (area < config.minBlobArea || area > config.maxBlobArea) {
                continue;
            }
            final int bw = maxX - minX + 1;
            final int bh = maxY - minY + 1;
            if (bw < 1 || bh < 1) continue;
            final float aspect = bh / (float) bw;
            if (aspect < config.aspectMin - MERGE_EPS
                    || aspect > config.aspectMax + MERGE_EPS) {
                continue;
            }
            blobs.add(new int[]{minX, minY, maxX, maxY, area});
            // stash average strength scaled by 1000 into slot 5
            blobs.set(blobs.size() - 1,
                    appendStrength(blobs.get(blobs.size() - 1),
                            strSum / Math.max(1, area)));
        }

        // Merge blobs whose centers are close (grid units).
        final List<int[]> merged = new ArrayList<int[]>(blobs);
        boolean changed = true;
        while (changed && merged.size() > 1) {
            changed = false;
            for (int i = 0; i < merged.size() && !changed; i++) {
                for (int j = i + 1; j < merged.size(); j++) {
                    final float d = centerDistance(merged.get(i), merged.get(j));
                    if (d <= config.mergeDistance) {
                        merged.set(i, union(merged.get(i), merged.get(j)));
                        merged.remove(j);
                        changed = true;
                        break;
                    }
                }
            }
        }

        // Emit targets in full-frame pixels.
        for (int[] b : merged) {
            final int x = Math.max(0, b[0] * step);
            final int y = Math.max(0, b[1] * step);
            final int w = Math.min(frame.width - x, (b[2] - b[0] + 1) * step);
            final int h = Math.min(frame.height - y, (b[3] - b[1] + 1) * step);
            if (w < 4 || h < 4) continue;

            final float conf = clamp01(
                    config.minConfidence
                            + (1f - config.minConfidence)
                                * (b[5] / 1000f));
            out.add(new EspTarget(x, y, w, h, "box", conf,
                    EspTarget.SOURCE_SCREEN));
        }
        return out;
    }

    private static int[] appendStrength(int[] blob, float avgStrength) {
        final int[] out = new int[blob.length + 1];
        System.arraycopy(blob, 0, out, 0, blob.length);
        out[blob.length] = Math.round(
                Math.max(0f, Math.min(1f, avgStrength)) * 1000f);
        return out;
    }

    private static float centerDistance(int[] a, int[] b) {
        final float ax = (a[0] + a[2]) / 2f;
        final float ay = (a[1] + a[3]) / 2f;
        final float bx = (b[0] + b[2]) / 2f;
        final float by = (b[1] + b[3]) / 2f;
        return (float) Math.sqrt((ax - bx) * (ax - bx)
                + (ay - by) * (ay - by));
    }

    private static int[] union(int[] a, int[] b) {
        final int minX = Math.min(a[0], b[0]);
        final int minY = Math.min(a[1], b[1]);
        final int maxX = Math.max(a[2], b[2]);
        final int maxY = Math.max(a[3], b[3]);
        final float wa = a[4], wb = b[4];
        final float strA = a[5] / 1000f, strB = b[5] / 1000f;
        final float avg = (strA * wa + strB * wb) / Math.max(1f, wa + wb);
        return new int[]{minX, minY, maxX, maxY,
                (int) (wa + wb), Math.round(avg * 1000f)};
    }

    private static boolean inRanges(EspConfig config,
                                    float h, float s, float v) {
        final List<EspConfig.Range> ranges = config.getRanges();
        for (int i = 0; i < ranges.size(); i++) {
            final EspConfig.Range rg = ranges.get(i);
            if (s < rg.sMin || v < rg.vMin) continue;
            boolean inHue;
            if (rg.hMin <= rg.hMax) {
                inHue = h >= rg.hMin && h <= rg.hMax;
            } else {
                // wrap: e.g. 335 -> 25
                inHue = h >= rg.hMin || h <= rg.hMax;
            }
            if (inHue) return true;
        }
        return false;
    }

    private static float clamp01(float f) {
        return f < 0f ? 0f : (f > 1f ? 1f : f);
    }
                    }
