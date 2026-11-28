package com.jaksim.fine;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FineRepository extends JpaRepository<Fine, Long> {

	List<Fine> findByMembershipIdIn(Collection<Long> membershipIds);

	/** 한 사람의 모든 벌금 기록(취소 포함). */
	List<Fine> findByMembershipId(Long membershipId);

	Optional<Fine> findByMembershipIdAndFineDate(Long membershipId, LocalDate fineDate);

	/** 그룹의 모든 벌금 기록(취소 포함, 구성원과 사용자 포함). 날짜가 최신인 순, 같은 날짜는 나중에 만든 순. */
	@Query("select f from Fine f join fetch f.membership m join fetch m.user where m.group.id = :groupId "
			+ "order by f.fineDate desc, f.id desc")
	List<Fine> findByGroupIdNewestFirst(@Param("groupId") Long groupId);

}
