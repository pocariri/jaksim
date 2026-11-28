package com.jaksim.exemption;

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

import com.jaksim.group.BetGroup;
import com.jaksim.group.Membership;

/**
 * data-model.md의 exemption 테이블(면제 신청).
 * 한 (membership_id, exempt_date)에 PENDING 또는 APPROVED는 하나뿐이다. REJECTED 뒤에는 다시 신청할 수 있으므로
 * DB 유일 제약을 걸지 않고, 그룹 행을 잠근 뒤 확인해 지킨다(ExemptionService).
 * 상태 전이: PENDING → APPROVED 또는 PENDING → REJECTED. 입력 규칙 검사는 ExemptionService에서 한다.
 */
@Entity
@Table(name = "exemption",
		indexes = @Index(name = "idx_exemption_membership_date", columnList = "membership_id, exempt_date"))
public class Exemption {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "membership_id", nullable = false)
	private Membership membership;

	/** 면제받을 날(한국 시간). */
	@Column(name = "exempt_date", nullable = false)
	private LocalDate exemptDate;

	/** 사유, 1~100자. */
	@Column(nullable = false, length = 100)
	private String reason;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private ExemptionStatus status;

	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	/** 승인하거나 거절한 시각. 대기 중이면 비어 있다. */
	@Column(name = "decided_at")
	private LocalDateTime decidedAt;

	protected Exemption() {
	}

	/** 새 신청은 대기(PENDING) 상태다. */
	public Exemption(Membership membership, LocalDate exemptDate, String reason, LocalDateTime createdAt) {
		this.membership = membership;
		this.exemptDate = exemptDate;
		this.reason = reason;
		this.status = ExemptionStatus.PENDING;
		this.createdAt = createdAt;
	}

	/** PENDING → APPROVED. 대기 중이 아니면 IllegalStateException(부르는 쪽이 먼저 409로 거른다). */
	public void approve(LocalDateTime at) {
		decide(ExemptionStatus.APPROVED, at);
	}

	/** PENDING → REJECTED. 대기 중이 아니면 IllegalStateException(부르는 쪽이 먼저 409로 거른다). */
	public void reject(LocalDateTime at) {
		decide(ExemptionStatus.REJECTED, at);
	}

	private void decide(ExemptionStatus next, LocalDateTime at) {
		if (status != ExemptionStatus.PENDING) {
			throw new IllegalStateException("이미 처리된 면제 신청이다: " + id);
		}
		this.status = next;
		this.decidedAt = at;
	}

	/**
	 * 조회할 때 보여 줄 상태. 처리 기간(그룹 종료 다음 날 끝)이 지나도록 대기 중이면 거절로 본다. 저장된 값은 바꾸지 않는다.
	 */
	public ExemptionStatus effectiveStatus(BetGroup group, LocalDate today) {
		if (status == ExemptionStatus.PENDING && today.isAfter(group.getEndDate().plusDays(1))) {
			return ExemptionStatus.REJECTED;
		}
		return status;
	}

	public Long getId() {
		return id;
	}

	public Membership getMembership() {
		return membership;
	}

	public LocalDate getExemptDate() {
		return exemptDate;
	}

	public String getReason() {
		return reason;
	}

	public ExemptionStatus getStatus() {
		return status;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public LocalDateTime getDecidedAt() {
		return decidedAt;
	}

}
