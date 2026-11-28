// 인증 사진 한 장. 사진 주소(Certification.photoUrl)를 그대로 img의 src로 쓴다.
// 사진을 불러오는 동안과 불러오지 못했을 때는 Figma의 사진 자리(연회색 + Image 기호)를 보여 준다.
import { useState } from 'react'
import { Icon } from './Icon'

interface CertificationPhotoProps {
  src: string
  /** 누구의 언제 사진인지 알 수 있는 대체 글 */
  alt: string
  /** 크기·둥글기 (예: 'aspect-square rounded-xl') */
  className?: string
  /** cover: 자리를 채우게 자른다(기본). contain: 사진 비율을 지키고 전체를 보여 준다(사진 크게 보기). */
  fit?: 'cover' | 'contain'
}

export function CertificationPhoto({ src, alt, className = '', fit = 'cover' }: CertificationPhotoProps) {
  const [failedSrc, setFailedSrc] = useState<string | null>(null)
  const failed = failedSrc === src

  return (
    <div className={`relative flex w-full items-center justify-center overflow-hidden bg-neutral ${className}`}>
      {failed ? (
        <span className="flex flex-col items-center gap-1 px-2 text-center text-ink-sub">
          <Icon name="image" size={32} />
          {/* bg/neutral 위라 보조 글자색은 3.9:1로 모자라서 회색 짙은 글자(exempt, 5.8:1)를 쓴다(PhotoUpload의 "올리는 중…"과 같다). */}
          <span className="text-xs text-exempt">
            <span className="sr-only">{alt}: </span>
            사진을 불러오지 못했어요
          </span>
        </span>
      ) : (
        <>
          <Icon name="image" size={32} className="absolute text-ink-mute" />
          <img
            src={src}
            alt={alt}
            loading="lazy"
            decoding="async"
            onError={() => setFailedSrc(src)}
            className={`relative size-full ${fit === 'contain' ? 'object-contain' : 'object-cover'}`}
          />
        </>
      )}
    </div>
  )
}
