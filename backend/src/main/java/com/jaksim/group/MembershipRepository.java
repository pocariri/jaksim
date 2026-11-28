package com.jaksim.group;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MembershipRepository extends JpaRepository<Membership, Long> {

	Optional<Membership> findByGroupIdAndUserId(Long groupId, Long userId);

	long countByGroupId(Long groupId);

	List<Membership> findByGroupIdIn(Collection<Long> groupIds);

	List<Membership> findByUserIdIn(Collection<Long> userIds);

	/** 그룹의 구성원(사용자 포함), 참여한 순. */
	@Query("select m from Membership m join fetch m.user where m.group.id = :groupId order by m.joinedAt, m.id")
	List<Membership> findMembersWithUser(@Param("groupId") Long groupId);

	/** 내가 속한 그룹(그룹 포함), 최근에 참여한 순. */
	@Query("select m from Membership m join fetch m.group where m.user.id = :userId order by m.joinedAt desc, m.id desc")
	List<Membership> findMyMembershipsWithGroup(@Param("userId") Long userId);

	/** 그룹별 구성원 수. 각 행은 [groupId, count]. */
	@Query("select m.group.id, count(m) from Membership m where m.group.id in :groupIds group by m.group.id")
	List<Object[]> countByGroupIds(@Param("groupIds") Collection<Long> groupIds);

}
