package com.jaksim.group;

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

import com.jaksim.auth.User;

/** data-model.md의 membership 테이블. */
@Entity
@Table(name = "membership", uniqueConstraints = @UniqueConstraint(columnNames = { "group_id", "user_id" }))
public class Membership {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "group_id", nullable = false)
	private BetGroup group;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private MemberRole role;

	/** 순위 동점 처리에 쓴다. */
	@Column(name = "joined_at", nullable = false)
	private LocalDateTime joinedAt;

	/** 참여한 날(한국 시간). 벌금 대상 시작일 = max(group.start_date, joined_date). */
	@Column(name = "joined_date", nullable = false)
	private LocalDate joinedDate;

	protected Membership() {
	}

	public Membership(BetGroup group, User user, MemberRole role, LocalDateTime joinedAt, LocalDate joinedDate) {
		this.group = group;
		this.user = user;
		this.role = role;
		this.joinedAt = joinedAt;
		this.joinedDate = joinedDate;
	}

	public Long getId() {
		return id;
	}

	public BetGroup getGroup() {
		return group;
	}

	public User getUser() {
		return user;
	}

	public MemberRole getRole() {
		return role;
	}

	public LocalDateTime getJoinedAt() {
		return joinedAt;
	}

	public LocalDate getJoinedDate() {
		return joinedDate;
	}

}
