// 올리기 전에 브라우저에서 사진을 줄인다(research.md 3번).
// - canvas로 그려 긴 변 1600px 이하의 JPEG로 바꾼다. 라이브러리는 쓰지 않는다.
// - 바꾸지 못하면(그림으로 읽지 못함, canvas 내보내기 실패 등) 원본을 그대로 돌려준다.
//   형식이 틀린 파일은 서버가 400과 이유(message)를 돌려주므로 화면은 그 문장을 보여 주면 된다.
// - 받는 형식(JPEG·PNG·WebP)과 아이폰 사진(HEIC·HEIF)만 바꾼다. 그 밖의 형식(GIF 등)을 JPEG로 바꿔
//   서버의 형식 검사(FR-013)를 비켜 가지 않게 하기 위해서다.
// - img 요소로 읽으면 브라우저가 EXIF 방향을 적용해 그리므로 세로 사진이 눕지 않는다.
//   다시 그려 내보내므로 위치 정보 같은 EXIF 정보도 함께 빠진다.

/** 긴 변의 최대 길이(px) */
export const MAX_SIDE = 1600
/** JPEG 품질(0~1) */
export const JPEG_QUALITY = 0.85

const CONVERTIBLE_TYPES = ['image/jpeg', 'image/png', 'image/webp', 'image/heic', 'image/heif']

/** 파일을 그림으로 읽는다. 읽지 못하면 null. */
async function loadImage(file: File): Promise<HTMLImageElement | null> {
  const url = URL.createObjectURL(file)
  try {
    const image = new Image()
    image.decoding = 'async'
    image.src = url
    await image.decode()
    return image
  } catch {
    return null
  } finally {
    URL.revokeObjectURL(url)
  }
}

function toBlob(canvas: HTMLCanvasElement, quality: number): Promise<Blob | null> {
  return new Promise((resolve) => {
    try {
      canvas.toBlob(resolve, 'image/jpeg', quality)
    } catch {
      resolve(null)
    }
  })
}

/** 'IMG_0001.HEIC' -> 'IMG_0001.jpg' */
function jpegName(name: string): string {
  const base = name.replace(/\.[^./\\]*$/, '')
  return `${base || 'photo'}.jpg`
}

/**
 * 긴 변이 maxSide 이하인 JPEG 파일로 바꿔 돌려준다. 바꾸지 못하면 받은 파일을 그대로 돌려준다.
 * 실패해도 던지지 않는다.
 */
export async function resizeImage(
  file: File,
  maxSide: number = MAX_SIDE,
  quality: number = JPEG_QUALITY,
): Promise<File> {
  if (!CONVERTIBLE_TYPES.includes(file.type.toLowerCase())) return file

  const image = await loadImage(file)
  if (!image) return file

  const sourceWidth = image.naturalWidth
  const sourceHeight = image.naturalHeight
  if (sourceWidth === 0 || sourceHeight === 0) return file

  const scale = Math.min(1, maxSide / Math.max(sourceWidth, sourceHeight))
  const width = Math.max(1, Math.round(sourceWidth * scale))
  const height = Math.max(1, Math.round(sourceHeight * scale))

  const canvas = document.createElement('canvas')
  canvas.width = width
  canvas.height = height
  const context = canvas.getContext('2d')
  if (!context) return file

  // JPEG에는 투명이 없으므로 PNG·WebP의 투명한 부분이 검게 나오지 않게 흰 바탕을 먼저 칠한다.
  context.fillStyle = '#ffffff'
  context.fillRect(0, 0, width, height)
  context.imageSmoothingQuality = 'high'
  try {
    context.drawImage(image, 0, 0, width, height)
  } catch {
    return file
  }

  const blob = await toBlob(canvas, quality)
  // 내보내기를 지원하지 않는 브라우저는 다른 형식(PNG)으로 내보낼 수 있으므로 JPEG일 때만 쓴다.
  if (!blob || blob.type !== 'image/jpeg' || blob.size === 0) return file

  return new File([blob], jpegName(file.name), { type: 'image/jpeg', lastModified: Date.now() })
}
