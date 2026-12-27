import { describe, expect, it } from 'vitest';
import {
  calculateTargetDimensions,
  formatFileSize,
  MAX_IMAGE_DIMENSION,
} from '../src/lib/imageCompressor';

describe('calculateTargetDimensions', () => {
  it('resizes a large landscape image so the longest edge is <= 1600px', () => {
    expect(calculateTargetDimensions(4000, 3000)).toEqual({ width: 1600, height: 1200 });
  });

  it('resizes a large portrait image keeping aspect ratio', () => {
    expect(calculateTargetDimensions(3000, 4000)).toEqual({ width: 1200, height: 1600 });
  });

  it('keeps small images unchanged', () => {
    expect(calculateTargetDimensions(800, 600)).toEqual({ width: 800, height: 600 });
  });

  it('never exceeds the default limit', () => {
    const result = calculateTargetDimensions(6000, 2000);
    expect(Math.max(result.width, result.height)).toBe(MAX_IMAGE_DIMENSION);
    expect(result).toEqual({ width: 1600, height: 533 });
  });

  it('rejects non-positive or invalid dimensions', () => {
    expect(() => calculateTargetDimensions(0, 100)).toThrow('Kích thước ảnh không hợp lệ');
    expect(() => calculateTargetDimensions(100, Number.NaN)).toThrow('Kích thước ảnh không hợp lệ');
  });
});

describe('formatFileSize', () => {
  it('formats bytes, KB and MB', () => {
    expect(formatFileSize(512)).toBe('512 B');
    expect(formatFileSize(2048)).toBe('2.0 KB');
    expect(formatFileSize(2 * 1024 * 1024)).toBe('2.00 MB');
  });
});
