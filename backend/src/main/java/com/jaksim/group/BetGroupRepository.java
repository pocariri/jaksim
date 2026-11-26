package com.jaksim.group;

import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BetGroupRepository extends JpaRepository<BetGroup, Long> {

	Optional<BetGroup> findByInviteCode(String inviteCode);

	boolean existsByInviteCode(String inviteCode);

	/**
	 * 그룹 행을 잠그며 읽는다(SELECT ... FOR UPDATE). 그룹의 상태를 바꾸는 작업은 트랜잭션 안에서 이것을 맨 먼저 부른다
	 * (data-model.md "잠금 규칙").
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select g from BetGroup g where g.id = :id")
	Optional<BetGroup> findByIdForUpdate(@Param("id") Long id);

}
