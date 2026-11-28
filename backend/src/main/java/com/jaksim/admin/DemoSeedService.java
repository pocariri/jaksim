package com.jaksim.admin;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.jaksim.admin.dto.DemoAccount;
import com.jaksim.admin.dto.DemoSeedResult;
import com.jaksim.auth.User;
import com.jaksim.auth.UserRepository;
import com.jaksim.certification.Certification;
import com.jaksim.certification.CertificationRepository;
import com.jaksim.certification.PhotoStorage;
import com.jaksim.certification.StoredPhoto;
import com.jaksim.common.ApiException;
import com.jaksim.common.ErrorCode;
import com.jaksim.exemption.Exemption;
import com.jaksim.exemption.ExemptionRepository;
import com.jaksim.fine.FineRepository;
import com.jaksim.fine.SettlementService;
import com.jaksim.group.BetGroup;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.GroupService;
import com.jaksim.group.MemberRole;
import com.jaksim.group.Membership;
import com.jaksim.group.MembershipRepository;
import com.jaksim.realtime.GroupChangedEvent;

/**
 * 시연 데이터(contracts/api.md "시연 데이터의 내용", 헌법 II). 시연 계정과 그 계정들의 그룹을 지우고 처음 상태로 다시 만든다.
 * 넣는 것: 기간, 사람(방장은 가상 구성원), 벌금 설정, 기간 중 참여자, 견본 사진, 인증 기록, 반려된 인증 1건, 승인된 면제 1건, 벌금.
 * 벌금은 직접 넣지 않고 정산 함수를 불러 만든다(계산 규칙을 한 곳에 두기 위해). 도윤이 상한(5,000원)에 닿는다.
 * 반려된 인증은 시연자(일반 구성원)가 원래 빠진 날(12번째 날 = 오늘-2)에 올렸다가 그날 22:00에 방장에게 반려된 것이다.
 * 빠진 날에 넣었으므로 벌금 금액·공동 기금·순위는 반려가 없을 때와 같고, 그날 벌금의 사유만 REJECTED가 된다.
 * 승인된 면제는 기간 중간에 참여한 하준이 원래 빠진 날(8번째 날 = 오늘-6)에 그날 07:10 신청하고 08:30 방장이 승인한 것이다.
 * 정산 전에 넣으므로 그날 벌금은 처음부터 생기지 않는다(하준 2일 빠짐 → 벌금 1,000원). unsettledDays(최대 5)로도
 * 언제나 정산된 날이라, 날짜별 정산 검증(9, 15번)의 건수는 면제가 없을 때와 같다.
 */
@Service
public class DemoSeedService {

	private static final Logger log = LoggerFactory.getLogger(DemoSeedService.class);

	static final String GOAL = "매일 30분 운동하기";
	static final int PAST_DAYS = 14;
	static final int FUTURE_DAYS = 7;
	static final int DAILY_FINE = 1000;
	static final int FINE_CAP = 5000;
	static final int MAX_UNSETTLED_DAYS = 5;
	/** 반려된 인증의 반려 시각. 지난날 인증은 07:00~20:59에 올라가므로 언제나 그 뒤다. */
	static final LocalTime REJECTED_AT = LocalTime.of(22, 0);
	/** 승인된 면제의 신청 시각과 승인 시각(그날). */
	static final LocalTime EXEMPTION_REQUESTED_AT = LocalTime.of(7, 10);
	static final LocalTime EXEMPTION_APPROVED_AT = LocalTime.of(8, 30);
	static final String EXEMPTION_REASON = "감기 몸살로 병원에 다녀왔어요";

	/**
	 * 시연에 나오는 사람들(참여한 순). 날짜는 시작일부터 센 번호(0 = 오늘-14, 14 = 오늘)다.
	 * 방장은 가상 구성원이고, 시연자(demo)는 일반 구성원이다. 시연자의 오늘 인증은 넣지 않는다(시연에서 직접 올린다).
	 */
	static final List<Person> PEOPLE = List.of(
			new Person("demo1", "지민", MemberRole.OWNER, 0, LocalTime.of(8, 0), Set.of(9), Set.of(), Set.of(), true),
			new Person("demo2", "서연", MemberRole.MEMBER, 0, LocalTime.of(8, 20), Set.of(), Set.of(), Set.of(), false),
			new Person("demo3", "도윤", MemberRole.MEMBER, 0, LocalTime.of(9, 5), Set.of(2, 5, 6, 10, 11, 13), Set.of(),
					Set.of(), false),
			// 12번째 날(오늘-2)에 올린 인증은 방장이 반려했다(시연 데이터의 "반려된 인증 1건").
			new Person("demo", "시연자", MemberRole.MEMBER, 0, LocalTime.of(10, 30), Set.of(3, 7, 12), Set.of(12),
					Set.of(), false),
			// 기간 중간(오늘-7)에 참여한 사람. 8번째 날(오늘-6)은 방장이 승인한 면제다(시연 데이터의 "승인된 면제 1건").
			new Person("demo4", "하준", MemberRole.MEMBER, 7, LocalTime.of(6, 30), Set.of(8, 12), Set.of(), Set.of(8),
					true));

	/** backend/src/main/resources/demo-photos/ 의 견본 그림(직접 그린 단순한 도형). */
	static final List<String> PHOTOS = List.of("demo-1.png", "demo-2.png", "demo-3.png", "demo-4.png",
			"demo-5.png", "demo-6.png");

	private final UserRepository userRepository;
	private final BetGroupRepository betGroupRepository;
	private final MembershipRepository membershipRepository;
	private final CertificationRepository certificationRepository;
	private final FineRepository fineRepository;
	private final ExemptionRepository exemptionRepository;
	private final GroupService groupService;
	private final SettlementService settlementService;
	private final PhotoStorage photoStorage;
	private final PasswordEncoder passwordEncoder;
	private final Clock clock;
	private final ApplicationEventPublisher eventPublisher;
	private final String demoPassword;

	public DemoSeedService(UserRepository userRepository, BetGroupRepository betGroupRepository,
			MembershipRepository membershipRepository, CertificationRepository certificationRepository,
			FineRepository fineRepository, ExemptionRepository exemptionRepository, GroupService groupService,
			SettlementService settlementService,
			PhotoStorage photoStorage,
			PasswordEncoder passwordEncoder, Clock clock, ApplicationEventPublisher eventPublisher,
			@Value("${jaksim.demo-password:}") String demoPassword) {
		this.userRepository = userRepository;
		this.betGroupRepository = betGroupRepository;
		this.membershipRepository = membershipRepository;
		this.certificationRepository = certificationRepository;
		this.fineRepository = fineRepository;
		this.exemptionRepository = exemptionRepository;
		this.groupService = groupService;
		this.settlementService = settlementService;
		this.photoStorage = photoStorage;
		this.passwordEncoder = passwordEncoder;
		this.clock = clock;
		this.eventPublisher = eventPublisher;
		this.demoPassword = demoPassword;
	}

	/**
	 * 시연 데이터를 지우고 다시 만든다. 한 트랜잭션으로 하고, 사진 파일은 커밋되면 옛 파일을, 실패하면 새 파일을 지운다.
	 * 기간은 실행하는 날 기준 오늘-14 ~ 오늘+7이라 언제 실행해도 오늘이 기간 안에 든다.
	 *
	 * @param unsettledDays 0이면 어제까지 정산한 상태. N이면 최근 N일(오늘-N ~ 어제)을 정산하지 않은 상태(0~5)
	 */
	@Transactional
	public DemoSeedResult seed(int unsettledDays) {
		String passwordHash = passwordEncoder.encode(requireDemoPassword());
		List<String> oldPhotos = new ArrayList<>();
		List<String> newPhotos = new ArrayList<>();
		deletePhotosAfterTransaction(oldPhotos, newPhotos);

		oldPhotos.addAll(deleteExisting());

		LocalDateTime now = LocalDateTime.now(clock);
		LocalDate today = now.toLocalDate();
		LocalDate start = today.minusDays(PAST_DAYS);
		LocalDate end = today.plusDays(FUTURE_DAYS);

		List<User> users = new ArrayList<>();
		for (Person p : PEOPLE) {
			users.add(userRepository.save(new User(p.loginId(), passwordHash, p.displayName(),
					start.minusDays(1).atTime(20, 0))));
		}
		BetGroup group = betGroupRepository.save(new BetGroup(GOAL, start, end, DAILY_FINE, FINE_CAP,
				groupService.newInviteCode(), users.getFirst(), start.atTime(PEOPLE.getFirst().joinTime())));

		List<DemoAccount> accounts = new ArrayList<>();
		for (int i = 0; i < PEOPLE.size(); i++) {
			Person p = PEOPLE.get(i);
			LocalDateTime joinedAt = start.plusDays(p.joinDay()).atTime(p.joinTime());
			Membership membership = membershipRepository
				.save(new Membership(group, users.get(i), p.role(), joinedAt, joinedAt.toLocalDate()));
			addCertifications(i, p, membership, joinedAt, start, now, newPhotos);
			addExemptions(p, membership, start);
			accounts.add(new DemoAccount(p.loginId(), p.displayName(), p.role()));
		}
		settlementService.settleGroup(group.getId(), today.minusDays(1L + unsettledDays));
		return new DemoSeedResult(group.getId(), group.getInviteCode(), accounts);
	}

	private String requireDemoPassword() {
		if (demoPassword == null || demoPassword.isBlank()) {
			throw new ApiException(ErrorCode.INTERNAL_ERROR, "환경 변수 DEMO_PASSWORD가 비어 있어 시연 계정을 만들 수 없어요.");
		}
		if (demoPassword.length() < 8 || demoPassword.length() > 64) {
			throw new ApiException(ErrorCode.INTERNAL_ERROR, "환경 변수 DEMO_PASSWORD는 8~64자여야 해요.");
		}
		return demoPassword;
	}

	/**
	 * 지난날은 빠진 날을 뺀 모든 날, 오늘은 certifiedToday인 사람만 인증을 넣는다.
	 * 빠진 날 가운데 rejectedDays는 반려된 인증을 넣는다(인정된 인증은 없다).
	 */
	private void addCertifications(int index, Person p, Membership membership, LocalDateTime joinedAt,
			LocalDate start, LocalDateTime now, List<String> newPhotos) {
		for (int day = p.joinDay(); day <= PAST_DAYS; day++) {
			boolean isToday = day == PAST_DAYS;
			boolean rejected = !isToday && p.rejectedDays().contains(day);
			if (!rejected && (isToday ? !p.certifiedToday() : p.missedDays().contains(day))) {
				continue;
			}
			LocalDate date = start.plusDays(day);
			LocalDateTime uploadedAt = isToday
					? latest(date.atStartOfDay(), now.minusMinutes(7L * (index + 1)))
					: date.atTime(7, 0).plusMinutes((index * 97L + day * 41L) % 840);
			uploadedAt = latest(uploadedAt, joinedAt.plusMinutes(5));
			StoredPhoto photo = copyPhoto(PHOTOS.get((index + day) % PHOTOS.size()));
			newPhotos.add(photo.fileName());
			Certification certification = new Certification(membership, date, photo.fileName(), photo.contentType(),
					uploadedAt);
			if (rejected) {
				certification.reject(date.atTime(REJECTED_AT));
			}
			certificationRepository.save(certification);
		}
	}

	/** 승인된 면제: 그날 아침에 신청하고 방장이 바로 승인한 것으로 넣는다. 벌금은 뒤의 정산이 이것을 보고 만들지 않는다. */
	private void addExemptions(Person p, Membership membership, LocalDate start) {
		for (int day : p.exemptDays()) {
			LocalDate date = start.plusDays(day);
			Exemption exemption = new Exemption(membership, date, EXEMPTION_REASON, date.atTime(EXEMPTION_REQUESTED_AT));
			exemption.approve(date.atTime(EXEMPTION_APPROVED_AT));
			exemptionRepository.save(exemption);
		}
	}

	private static LocalDateTime latest(LocalDateTime a, LocalDateTime b) {
		return a.isAfter(b) ? a : b;
	}

	private StoredPhoto copyPhoto(String name) {
		try (InputStream in = new ClassPathResource("demo-photos/" + name).getInputStream()) {
			return photoStorage.save(in);
		}
		catch (IOException e) {
			throw new UncheckedIOException("견본 그림을 읽지 못했어요: " + name, e);
		}
	}

	/**
	 * 시연 계정과, 시연 계정이 방장인 그룹, 시연 계정이 속한 구성원 자격, 그 그룹들의 모든 구성원 자격·인증·벌금·면제를 지운다.
	 * 시연 계정이 아닌 사용자는 지우지 않는다(시연 그룹에 참여했던 자격만 지운다). 지운 인증의 사진 파일 이름을 돌려준다.
	 * 건드린 그룹(지운 옛 시연 그룹, 시연 계정이 빠진 다른 그룹)에는 커밋 뒤 changed를 보낸다. 새 시연 그룹은 id가 바뀌므로
	 * 옛 시연 그룹을 열어 둔 화면은 다시 불러올 때 404를 받는다(새 그룹으로 옮겨 가지는 않는다).
	 */
	private List<String> deleteExisting() {
		List<User> users = userRepository.findByLoginIdIn(PEOPLE.stream().map(Person::loginId).toList());
		if (users.isEmpty()) {
			return List.of();
		}
		List<Long> userIds = users.stream().map(User::getId).toList();
		List<BetGroup> ownedGroups = betGroupRepository.findByOwnerIdIn(userIds);

		Map<Long, Membership> memberships = new LinkedHashMap<>();
		if (!ownedGroups.isEmpty()) {
			membershipRepository.findByGroupIdIn(ownedGroups.stream().map(BetGroup::getId).toList())
				.forEach(m -> memberships.put(m.getId(), m));
		}
		membershipRepository.findByUserIdIn(userIds).forEach(m -> memberships.put(m.getId(), m));

		// 잠금 규칙(data-model.md): 바꿀 그룹의 행을 먼저 잠근다. 교착을 피하려고 id 순서로 잠근다.
		Set<Long> touchedGroupIds = new TreeSet<>();
		ownedGroups.forEach(g -> touchedGroupIds.add(g.getId()));
		memberships.values().forEach(m -> touchedGroupIds.add(m.getGroup().getId()));
		touchedGroupIds.forEach(betGroupRepository::findByIdForUpdate);
		touchedGroupIds.forEach(id -> eventPublisher.publishEvent(new GroupChangedEvent(id)));

		List<String> photos = new ArrayList<>();
		if (!memberships.isEmpty()) {
			List<Long> membershipIds = List.copyOf(memberships.keySet());
			fineRepository.deleteAllInBatch(fineRepository.findByMembershipIdIn(membershipIds));
			exemptionRepository.deleteAllInBatch(exemptionRepository.findByMembershipIdIn(membershipIds));
			List<Certification> certifications = certificationRepository.findByMembershipIdIn(membershipIds);
			certifications.forEach(c -> photos.add(c.getPhotoPath()));
			certificationRepository.deleteAllInBatch(certifications);
			membershipRepository.deleteAllInBatch(memberships.values());
		}
		betGroupRepository.deleteAllInBatch(ownedGroups);
		userRepository.deleteAllInBatch(users);
		return photos;
	}

	/** 커밋되면 지운 인증의 옛 사진을, 실패하면 이번에 복사한 새 사진을 지운다. */
	private void deletePhotosAfterTransaction(List<String> oldPhotos, List<String> newPhotos) {
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				deleteQuietly(status == STATUS_COMMITTED ? oldPhotos : newPhotos);
			}
		});
	}

	private void deleteQuietly(List<String> fileNames) {
		for (String fileName : fileNames) {
			try {
				photoStorage.delete(fileName);
			}
			catch (RuntimeException e) {
				log.warn("시연 데이터의 사진 파일을 지우지 못했다: {}", fileName, e);
			}
		}
	}

	/**
	 * @param joinDay 참여한 날(시작일부터 센 번호)
	 * @param missedDays 지난날 가운데 인정된 인증이 없는 날(시작일부터 센 번호)
	 * @param rejectedDays missedDays 가운데 인증을 올렸다가 방장에게 반려된 날. 방장에게는 넣지 않는다(자기 인증은 반려 불가)
	 * @param exemptDays missedDays 가운데 승인된 면제가 있는 날(지난날)
	 * @param certifiedToday 오늘 이미 인증했는가
	 */
	record Person(String loginId, String displayName, MemberRole role, int joinDay, LocalTime joinTime,
			Set<Integer> missedDays, Set<Integer> rejectedDays, Set<Integer> exemptDays, boolean certifiedToday) {

		Person {
			if (!missedDays.containsAll(rejectedDays)) {
				throw new IllegalArgumentException("반려된 날은 빠진 날이어야 한다: " + loginId);
			}
			if (!missedDays.containsAll(exemptDays)) {
				throw new IllegalArgumentException("면제된 날은 빠진 날이어야 한다: " + loginId);
			}
			if (role == MemberRole.OWNER && !rejectedDays.isEmpty()) {
				throw new IllegalArgumentException("방장의 인증은 반려할 수 없다: " + loginId);
			}
		}

	}

}
