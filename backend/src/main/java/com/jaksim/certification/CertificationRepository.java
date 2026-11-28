package com.jaksim.certification;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CertificationRepository extends JpaRepository<Certification, Long> {

	boolean existsByMembershipIdAndCertDateAndStatus(Long membershipId, LocalDate certDate,
			CertificationStatus status);

	/** 그룹의 한 날짜 인증(상태 무관), 올린 순. */
	@Query("select c from Certification c where c.membership.group.id = :groupId and c.certDate = :date "
			+ "order by c.uploadedAt, c.id")
	List<Certification> findByGroupIdAndCertDate(@Param("groupId") Long groupId, @Param("date") LocalDate date);

	List<Certification> findByMembershipIdIn(Collection<Long> membershipIds);

	/** 인증이 속한 그룹의 id. 반려할 때 인증 행을 읽기 전에 그룹 행부터 잠그려고 쓴다. */
	@Query("select c.membership.group.id from Certification c where c.id = :id")
	Optional<Long> findGroupIdById(@Param("id") Long id);

	/** 한 사람의 반려된 인증, 반려된 시각이 최신인 순(같으면 id가 큰 순). 폰 화면의 myRejections에 쓴다. */
	List<Certification> findByMembershipIdAndStatusOrderByRejectedAtDescIdDesc(Long membershipId,
			CertificationStatus status);

	/** 그룹의 모든 인증(상태 무관), 올린 순. 현황판에서 쓴다. */
	@Query("select c from Certification c where c.membership.group.id = :groupId order by c.uploadedAt, c.id")
	List<Certification> findByGroupId(@Param("groupId") Long groupId);

}
