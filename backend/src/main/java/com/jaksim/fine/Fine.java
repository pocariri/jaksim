package com.jaksim.fine;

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
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import com.jaksim.group.Membership;

/**
 * data-model.md의 fine 테이블(벌금 기록). 한 (membership_id, fine_date)에 하나뿐이다(FR-022).
 * 상태 전이는 유효 → 취소 한 방향뿐이고, 취소된 기록은 지우지 않는다(FR-019).
 * 벌금을 만들고 취소하는 규칙(reconcile)은 정산(US4)에 있다.
 */
@Entity
@Table(name = "fine", uniqueConstraints = @UniqueConstraint(name = "uk_fine_membership_date",
		columnNames = { "membership_id", "fine_date" }))
public class Fine {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "membership_id", nullable = false)
	private Membership membership;

	@Column(name = "fine_date", nullable = false)
	private LocalDate fineDate;

	/** 원 단위. 항상 그룹의 daily_fine. */
	@Column(nullable = false)
	private int amount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private FineReason reason;

	/** 면제 승인 등으로 취소되면 참. */
	@Column(nullable = false)
	private boolean cancelled;

	@Column(name = "cancelled_at")
	private LocalDateTime cancelledAt;

	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	protected Fine() {
	}

	public Fine(Membership membership, LocalDate fineDate, int amount, FineReason reason, LocalDateTime createdAt) {
		this.membership = membership;
		this.fineDate = fineDate;
		this.amount = amount;
		this.reason = reason;
		this.createdAt = createdAt;
	}

	/** 유효 → 취소. 되돌리기는 없다. */
	public void cancel(LocalDateTime at) {
		this.cancelled = true;
		this.cancelledAt = at;
	}

	public Long getId() {
		return id;
	}

	public Membership getMembership() {
		return membership;
	}

	public LocalDate getFineDate() {
		return fineDate;
	}

	public int getAmount() {
		return amount;
	}

	public FineReason getReason() {
		return reason;
	}

	public boolean isCancelled() {
		return cancelled;
	}

	public LocalDateTime getCancelledAt() {
		return cancelledAt;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

}
