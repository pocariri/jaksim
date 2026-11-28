package com.jaksim.group;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import com.jaksim.auth.User;

/**
 * data-model.md의 bet_group 테이블. 만든 뒤에는 goal, 기간, 벌금, 상한을 바꾸지 않는다.
 * 입력 규칙 검사는 GroupService에서 한다.
 */
@Entity
@Table(name = "bet_group")
public class BetGroup {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 50)
	private String goal;

	@Column(name = "start_date", nullable = false)
	private LocalDate startDate;

	@Column(name = "end_date", nullable = false)
	private LocalDate endDate;

	@Column(name = "daily_fine", nullable = false)
	private int dailyFine;

	/** 비어 있으면 상한 없음. */
	@Column(name = "fine_cap")
	private Integer fineCap;

	@Column(name = "invite_code", nullable = false, unique = true, length = 8)
	private String inviteCode;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "owner_id", nullable = false)
	private User owner;

	/** 벌금 정산을 마친 마지막 날짜. 비어 있으면 정산한 날이 없다. */
	@Column(name = "last_settled_date")
	private LocalDate lastSettledDate;

	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	protected BetGroup() {
	}

	public BetGroup(String goal, LocalDate startDate, LocalDate endDate, int dailyFine, Integer fineCap,
			String inviteCode, User owner, LocalDateTime createdAt) {
		this.goal = goal;
		this.startDate = startDate;
		this.endDate = endDate;
		this.dailyFine = dailyFine;
		this.fineCap = fineCap;
		this.inviteCode = inviteCode;
		this.owner = owner;
		this.createdAt = createdAt;
	}

	public Long getId() {
		return id;
	}

	public String getGoal() {
		return goal;
	}

	public LocalDate getStartDate() {
		return startDate;
	}

	public LocalDate getEndDate() {
		return endDate;
	}

	public int getDailyFine() {
		return dailyFine;
	}

	public Integer getFineCap() {
		return fineCap;
	}

	public String getInviteCode() {
		return inviteCode;
	}

	public User getOwner() {
		return owner;
	}

	public LocalDate getLastSettledDate() {
		return lastSettledDate;
	}

	/** 벌금 정산을 마친 마지막 날짜를 기록한다(SettlementService). */
	public void markSettledThrough(LocalDate date) {
		this.lastSettledDate = date;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

}
