package com.homesos247.common.util;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Đọc tag EXIF Orientation (0x0112) trong APP1 của JPEG; trả 1..8, mặc định 1. */
final class JpegExifOrientation {
    private JpegExifOrientation() {}

    static int read(byte[] data) {
        if (data == null || data.length < 4 || (data[0] & 0xFF) != 0xFF || (data[1] & 0xFF) != 0xD8) return 1;
        int pos = 2;
        while (pos + 4 <= data.length) {
            if ((data[pos] & 0xFF) != 0xFF) return 1;
            int marker = data[pos + 1] & 0xFF;
            if (marker == 0xDA || marker == 0xD9) return 1;
            int len = ((data[pos + 2] & 0xFF) << 8) | (data[pos + 3] & 0xFF);
            if (len < 2 || pos + 2 + len > data.length) return 1;
            if (marker == 0xE1 && len >= 8 && data[pos + 4] == 'E' && data[pos + 5] == 'x'
                    && data[pos + 6] == 'i' && data[pos + 7] == 'f') {
                int tiff = pos + 10;
                if (tiff + 8 > data.length) return 1;
                boolean little = data[tiff] == 'I' && data[tiff + 1] == 'I';
                ByteBuffer bb = ByteBuffer.wrap(data, tiff, data.length - tiff)
                        .slice()
                        .order(little ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
                if (bb.getShort(2) != 42) return 1;
                int ifd = bb.getInt(4);
                if (ifd < 0 || ifd + 2 > bb.limit()) return 1;
                int count = bb.getShort(ifd) & 0xFFFF;
                for (int i = 0; i < count; i++) {
                    int entry = ifd + 2 + i * 12;
                    if (entry + 12 > bb.limit()) return 1;
                    if ((bb.getShort(entry) & 0xFFFF) == 0x0112) {
                        int val = bb.getShort(entry + 8) & 0xFFFF;
                        return val >= 1 && val <= 8 ? val : 1;
                    }
                }
                return 1;
            }
            pos += 2 + len;
        }
        return 1;
    }
}
