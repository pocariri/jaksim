package com.jaksim.certification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import com.jaksim.auth.User;
import com.jaksim.auth.UserRepository;
import com.jaksim.group.BetGroup;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MemberRole;
import com.jaksim.group.Membership;
import com.jaksim.group.MembershipRepository;

@DataJpaTest
class CertificationEntityTest {

	static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 26, 12, 0);
	static final LocalDate TODAY = NOW.toLocalDate();

	@Autowired
	UserRepository userRepository;

	@Autowired
	BetGroupRepository betGroupRepository;

	@Autowired
	MembershipRepository membershipRepository;

	@Autowired
	CertificationRepository certificationRepository;

	BetGroup group;
	Membership owner;
	Membership friend;

	@BeforeEach
	void setUp() {
		User ownerUser = userRepository.save(new User("owner01", "$2a$hash", "방장", NOW));
		User friendUser = userRepository.save(new User("friend01", "$2a$hash", "친구", NOW));
		group = betGroupRepository.save(new BetGroup("매일 운동", TODAY, TODAY.plusDays(13), 1000, null, "ABCD1234",
				ownerUser, NOW));
		owner = membershipRepository.save(new Membership(group, ownerUser, MemberRole.OWNER, NOW, TODAY));
		friend = membershipRepository.save(new Membership(group, friendUser, MemberRole.MEMBER, NOW, TODAY));
	}

	@Test
	void 올린_인증은_APPROVED로_저장되고_모든_필드를_읽는다() {
		Certification saved = certificationRepository
			.saveAndFlush(new Certification(owner, TODAY, "0123abcd.jpg", "image/jpeg", NOW));

		Certification found = certificationRepository.findById(saved.getId()).orElseThrow();
		assertThat(found.getMembership().getId()).isEqualTo(owner.getId());
		assertThat(found.getCertDate()).isEqualTo(TODAY);
		assertThat(found.getPhotoPath()).isEqualTo("0123abcd.jpg");
		assertThat(found.getContentType()).isEqualTo("image/jpeg");
		assertThat(found.getStatus()).isEqualTo(CertificationStatus.APPROVED);
		assertThat(found.getUploadedAt()).isEqualTo(NOW);
		assertThat(found.getRejectedAt()).isNull();
	}

	@Test
	void 그날_APPROVED_인증이_있는지_구성원별로_확인한다() {
		certificationRepository.saveAndFlush(new Certification(owner, TODAY, "a.jpg", "image/jpeg", NOW));

		assertThat(certificationRepository.existsByMembershipIdAndCertDateAndStatus(owner.getId(), TODAY,
				CertificationStatus.APPROVED)).isTrue();
		assertThat(certificationRepository.existsByMembershipIdAndCertDateAndStatus(owner.getId(),
				TODAY.minusDays(1), CertificationStatus.APPROVED)).isFalse();
		assertThat(certificationRepository.existsByMembershipIdAndCertDateAndStatus(friend.getId(), TODAY,
				CertificationStatus.APPROVED)).isFalse();
	}

	@Test
	void 그룹의_한_날짜_인증을_올린_순서대로_읽는다() {
		certificationRepository.save(new Certification(friend, TODAY, "b.jpg", "image/png", NOW.plusMinutes(5)));
		certificationRepository.save(new Certification(owner, TODAY, "a.jpg", "image/jpeg", NOW));
		certificationRepository.save(new Certification(owner, TODAY.minusDays(1), "c.jpg", "image/jpeg",
				NOW.minusDays(1)));
		certificationRepository.flush();

		assertThat(certificationRepository.findByGroupIdAndCertDate(group.getId(), TODAY))
			.extracting(Certification::getPhotoPath)
			.containsExactly("a.jpg", "b.jpg");
	}

}
