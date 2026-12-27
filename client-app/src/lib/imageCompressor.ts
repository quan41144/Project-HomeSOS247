export interface CompressedImageResult {
  file: File;
  previewUrl: string;
  width: number;
  height: number;
  originalWidth: number;
  originalHeight: number;
  originalSizeBytes: number;
  compressedSizeBytes: number;
}

export const MAX_IMAGE_DIMENSION = 1600;
export const MAX_SOURCE_IMAGE_BYTES = 20 * 1024 * 1024;

export function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

/** Tính kích thước đích giữ nguyên tỉ lệ, cạnh dài không vượt quá maxDimension. */
export function calculateTargetDimensions(
  width: number,
  height: number,
  maxDimension = MAX_IMAGE_DIMENSION
): { width: number; height: number } {
  if (!Number.isFinite(width) || !Number.isFinite(height) || width <= 0 || height <= 0) {
    throw new Error('Kích thước ảnh không hợp lệ');
  }
  const limit = Math.max(1, Math.floor(maxDimension));
  const scale = Math.min(1, limit / Math.max(width, height));
  return {
    width: Math.max(1, Math.round(width * scale)),
    height: Math.max(1, Math.round(height * scale)),
  };
}

export function revokePreviewUrl(url?: string | null): void {
  if (url && url.startsWith('blob:')) {
    URL.revokeObjectURL(url);
  }
}

export async function compressImage(
  file: File,
  maxDimension = MAX_IMAGE_DIMENSION,
  quality = 0.82
): Promise<CompressedImageResult> {
  if (!file.type.startsWith('image/')) {
    throw new Error('Vui lòng chọn tệp hình ảnh (JPG/PNG)');
  }
  if (file.size > MAX_SOURCE_IMAGE_BYTES) {
    throw new Error(
      `Ảnh quá lớn (${formatFileSize(file.size)}). Vui lòng chọn ảnh tối đa ${formatFileSize(MAX_SOURCE_IMAGE_BYTES)}.`
    );
  }

  const sourceUrl = URL.createObjectURL(file);

  try {
    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const el = new Image();
      el.onload = () => resolve(el);
      el.onerror = () => reject(new Error('Không thể đọc tệp hình ảnh'));
      el.src = sourceUrl;
    });

    const originalWidth = img.naturalWidth;
    const originalHeight = img.naturalHeight;
    const { width, height } = calculateTargetDimensions(
      originalWidth,
      originalHeight,
      maxDimension
    );

    const canvas = document.createElement('canvas');
    canvas.width = width;
    canvas.height = height;

    const ctx = canvas.getContext('2d');
    if (!ctx) throw new Error('Trình duyệt không hỗ trợ xử lý ảnh Canvas');
    ctx.imageSmoothingEnabled = true;
    ctx.imageSmoothingQuality = 'high';
    // Nền trắng để ảnh PNG có nền trong suốt không bị đen khi chuyển sang JPEG.
    ctx.fillStyle = '#ffffff';
    ctx.fillRect(0, 0, width, height);
    ctx.drawImage(img, 0, 0, width, height);

    const blob = await new Promise<Blob>((resolve, reject) => {
      canvas.toBlob(
        (b) => (b ? resolve(b) : reject(new Error('Nén ảnh thất bại'))),
        'image/jpeg',
        quality
      );
    });

    const baseName = file.name.replace(/\.[^.]+$/, '') || 'image';
    const compressedFile = new File([blob], `${baseName}.jpg`, {
      type: 'image/jpeg',
      lastModified: Date.now(),
    });

    return {
      file: compressedFile,
      previewUrl: URL.createObjectURL(compressedFile),
      width,
      height,
      originalWidth,
      originalHeight,
      originalSizeBytes: file.size,
      compressedSizeBytes: compressedFile.size,
    };
  } finally {
    URL.revokeObjectURL(sourceUrl);
  }
}
