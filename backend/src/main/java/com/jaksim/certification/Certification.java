package com.jaksim.certification;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import com.jaksim.group.Membership;

/**
 * data-model.md의 certification 테이블.
 * 한 (membership_id, cert_date)에 APPROVED는 하나뿐이다. REJECTED는 여러 개일 수 있으므로 DB 유일 제약을 걸지 않고,
 * 그룹 행을 잠근 뒤 APPROVED가 있는지 확인해 지킨다(CertificationService).
 */
@Entity
@Table(name = "certification",
		indexes = @Index(name = "idx_certification_membership_date", columnList = "membership_id, cert_date"))
public class Certification {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "membership_id", nullable = false)
	private Membership membership;

	/** 서버가 사진을 모두 받은 시각의 날짜(한국 시간). */
	@Column(name = "cert_date", nullable = false)
	private LocalDate certDate;

	/** 사진 저장 폴더 안의 무작위 파일 이름. */
	@Column(name = "photo_path", nullable = false, length = 100)
	private String photoPath;

	/** image/jpeg, image/png, image/webp */
	@Column(name = "content_type", nullable = false, length = 20)
	private String contentType;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private CertificationStatus status;

	@Column(name = "uploaded_at", nullable = false)
	private LocalDateTime uploadedAt;

	/** 반려(US6)한 시각. 반려되지 않았으면 비어 있다. */
	@Column(name = "rejected_at")
	private LocalDateTime rejectedAt;

	protected Certification() {
	}

	/** 올리면 바로 인정된다(APPROVED, FR-012). */
	public Certification(Membership membership, LocalDate certDate, String photoPath, String contentType,
			LocalDateTime uploadedAt) {
		this.membership = membership;
		this.certDate = certDate;
		this.photoPath = photoPath;
		this.contentType = contentType;
		this.status = CertificationStatus.APPROVED;
		this.uploadedAt = uploadedAt;
	}

	/** 반려(US6): APPROVED → REJECTED. 되돌리기는 없다. 이미 반려됐으면 IllegalStateException(부르는 쪽이 먼저 409로 거른다). */
	public void reject(LocalDateTime at) {
		if (status != CertificationStatus.APPROVED) {
			throw new IllegalStateException("이미 반려된 인증이다: " + id);
		}
		this.status = CertificationStatus.REJECTED;
		this.rejectedAt = at;
	}

	public Long getId() {
		return id;
	}

	public Membership getMembership() {
		return membership;
	}

	public LocalDate getCertDate() {
		return certDate;
	}

	public String getPhotoPath() {
		return photoPath;
	}

	public String getContentType() {
		return contentType;
	}

	public CertificationStatus getStatus() {
		return status;
	}

	public LocalDateTime getUploadedAt() {
		return uploadedAt;
	}

	public LocalDateTime getRejectedAt() {
		return rejectedAt;
	}

}
