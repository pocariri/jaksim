package com.jaksim.exemption;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExemptionRepository extends JpaRepository<Exemption, Long> {

	/** 한 사람의 한 날짜에 이 상태들의 신청이 있는가. 중복 신청 검사(PENDING, APPROVED)에 쓴다. */
	boolean existsByMembershipIdAndExemptDateAndStatusIn(Long membershipId, LocalDate exemptDate,
			Collection<ExemptionStatus> statuses);

	/** 한 사람의 한 날짜에 이 상태의 신청이 있는가. 벌금 맞추기에 넘길 "승인된 면제 있음"에 쓴다. */
	boolean existsByMembershipIdAndExemptDateAndStatus(Long membershipId, LocalDate exemptDate,
			ExemptionStatus status);

	/** 그룹의 모든 신청(구성원과 사용자 포함), 최근에 낸 순(같으면 id가 큰 순). 방장의 목록에 쓴다. */
	@Query("select e from Exemption e join fetch e.membership m join fetch m.user where m.group.id = :groupId "
			+ "order by e.createdAt desc, e.id desc")
	List<Exemption> findByGroupIdNewestFirst(@Param("groupId") Long groupId);

	/** 한 사람의 신청(구성원과 사용자 포함), 최근에 낸 순. 구성원의 목록에 쓴다. */
	@Query("select e from Exemption e join fetch e.membership m join fetch m.user where m.id = :membershipId "
			+ "order by e.createdAt desc, e.id desc")
	List<Exemption> findByMembershipIdNewestFirst(@Param("membershipId") Long membershipId);

	/** 그룹의 한 상태의 신청. 현황판과 폰 화면이 승인된 면제를 읽을 때 쓴다. */
	@Query("select e from Exemption e where e.membership.group.id = :groupId and e.status = :status")
	List<Exemption> findByGroupIdAndStatus(@Param("groupId") Long groupId, @Param("status") ExemptionStatus status);

	/** 신청이 속한 그룹의 id. 승인·거절할 때 신청 행을 읽기 전에 그룹 행부터 잠그려고 쓴다. */
	@Query("select e.membership.group.id from Exemption e where e.id = :id")
	Optional<Long> findGroupIdById(@Param("id") Long id);

	List<Exemption> findByMembershipIdIn(Collection<Long> membershipIds);

}
