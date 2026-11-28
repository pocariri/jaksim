package com.jaksim.realtime;

import static com.jaksim.support.ApiSteps.createGroup;
import static com.jaksim.support.ApiSteps.id;
import static com.jaksim.support.ApiSteps.inviteCode;
import static com.jaksim.support.ApiSteps.join;
import static com.jaksim.support.ApiSteps.signup;
import static com.jaksim.support.ApiSteps.uploadJpeg;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.jaksim.auth.UserRepository;
import com.jaksim.certification.CertificationRepository;
import com.jaksim.certification.CertificationStatus;
import com.jaksim.exemption.ExemptionRepository;
import com.jaksim.exemption.ExemptionStatus;
import com.jaksim.fine.FineRepository;
import com.jaksim.fine.SettlementResult;
import com.jaksim.fine.SettlementService;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MembershipRepository;
import com.jaksim.realtime.GroupEventHubTest.RecordingEmitter;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/**
 * 그룹의 상태를 바꾸는 작업이 커밋된 뒤 그 그룹의 연결에만 changed를 보내는지(contracts/api.md "실시간 알림 (SSE)").
 * 대상: 그룹 참여, 인증 올리기, 반려, 면제 신청·승인·거절, 정산(벌금 0건이어도 그룹마다), 시연 데이터 다시 만들기. 실패해 롤백된 요청은 보내지 않는다.
 * 연결은 보낸 글자를 모아 두는 가짜를 앱의 연결 목록에 직접 넣는다. changed를 받는 순간 DB를 읽어, 새 데이터가 이미 보이는지도 본다.
 * 고정 시계 기준 오늘 = 2026-11-26. 테스트용 운영자 키와 비밀번호는 비밀이 아닌 아무 값이다.
 */
@SpringBootTest(properties = { "jaksim.admin-key=" + GroupChangedPublishTest.KEY,
		"jaksim.demo-password=demo-pass-1234" })
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class GroupChangedPublishTest {

	static final String KEY = "test-admin-key";
	static final String CHANGED = "event: changed\ndata:\n\n";
	static final LocalDate TODAY = TestClockConfig.TODAY;
	static final Path PHOTO_DIR = tempDir();
	static final AtomicLong MARKERS = new AtomicLong(800_000);

	@DynamicPropertySource
	static void photoDir(DynamicPropertyRegistry registry) {
		registry.add("jaksim.photo-dir", PHOTO_DIR::toString);
	}

	@Autowired
	MockMvc mockMvc;

	@Autowired
	MutableClock clock;

	@Autowired
	GroupEventHub hub;

	@Autowired
	SettlementService settlementService;

	@Autowired
	UserRepository userRepository;

	@Autowired
	BetGroupRepository betGroupRepository;

	@Autowired
	MembershipRepository membershipRepository;

	@Autowired
	CertificationRepository certificationRepository;

	@Autowired
	FineRepository fineRepository;

	@Autowired
	ExemptionRepository exemptionRepository;

	MockHttpSession alice;
	MockHttpSession bob;
	MockHttpSession charlie;
	long groupA;
	String inviteA;
	long groupB;

	@BeforeEach
	void setUp() throws Exception {
		clock.setToday(TODAY);
		alice = signup(mockMvc, "alice01", "앨리스");
		bob = signup(mockMvc, "bob01", "밥");
		charlie = signup(mockMvc, "charlie01", "찰리");
		String a = createGroup(mockMvc, alice, "매일 운동", "2026-11-26", "2026-12-09", 1000, null);
		groupA = id(a);
		inviteA = inviteCode(a);
		groupB = id(createGroup(mockMvc, charlie, "매일 독서", "2026-11-26", "2026-12-09", 1000, null));
	}

	@AfterEach
	void cleanUp() throws IOException {
		exemptionRepository.deleteAllInBatch();
		fineRepository.deleteAllInBatch();
		certificationRepository.deleteAllInBatch();
		membershipRepository.deleteAllInBatch();
		betGroupRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
		try (Stream<Path> files = Files.list(PHOTO_DIR)) {
			for (Path file : files.toList()) {
				Files.delete(file);
			}
		}
	}

	// ---- 그룹 참여 ----

	@Test
	void 참여하면_그_그룹에만_changed가_가고_받는_순간_새_구성원이_보인다() throws Exception {
		ObservingEmitter a = observe(groupA, () -> membershipRepository.countByGroupId(groupA));
		RecordingEmitter b = connect(groupB);

		join(mockMvc, bob, inviteA);

		await().atMost(Duration.ofSeconds(2)).until(() -> a.text().contains(CHANGED));
		assertThat(a.seenAtChanged).containsExactly(2L);
		flush();
		assertThat(b.text()).doesNotContain("event: changed");
	}

	@Test
	void 기간이_끝나_참여에_실패하면_보내지_않는다() throws Exception {
		RecordingEmitter a = connect(groupA);
		clock.setToday(LocalDate.of(2026, 12, 10));

		mockMvc.perform(post("/api/groups/join").session(bob)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"inviteCode\":\"%s\"}".formatted(inviteA)))
			.andExpect(status().isConflict());

		flush();
		assertThat(a.text()).doesNotContain("event: changed");
	}

	// ---- 인증 올리기 ----

	@Test
	void 인증을_올리면_그_그룹에만_changed가_가고_받는_순간_인증이_보인다() throws Exception {
		join(mockMvc, bob, inviteA);
		ObservingEmitter a = observe(groupA, () -> (long) certificationRepository.findByGroupId(groupA).size());
		RecordingEmitter b = connect(groupB);

		uploadJpeg(mockMvc, bob, groupA).andExpect(status().isCreated());

		await().atMost(Duration.ofSeconds(2)).until(() -> a.text().contains(CHANGED));
		assertThat(a.seenAtChanged).containsExactly(1L);
		flush();
		assertThat(b.text()).doesNotContain("event: changed");
	}

	@Test
	void 오늘_이미_인증해_409로_실패하면_보내지_않는다() throws Exception {
		join(mockMvc, bob, inviteA);
		uploadJpeg(mockMvc, bob, groupA).andExpect(status().isCreated());
		RecordingEmitter a = connect(groupA);

		uploadJpeg(mockMvc, bob, groupA).andExpect(status().isConflict());

		flush();
		assertThat(a.text()).doesNotContain("event: changed");
	}

	// ---- 반려(US6) ----

	@Test
	void 방장이_반려하면_그_그룹에만_changed가_가고_받는_순간_반려가_보인다() throws Exception {
		join(mockMvc, bob, inviteA);
		long cert = id(uploadJpeg(mockMvc, bob, groupA).andReturn().getResponse().getContentAsString());
		ObservingEmitter a = observe(groupA, () -> certificationRepository.findByGroupId(groupA)
			.stream()
			.filter(c -> c.getStatus() == CertificationStatus.REJECTED)
			.count());
		RecordingEmitter b = connect(groupB);

		mockMvc.perform(post("/api/certifications/{id}/reject", cert).session(alice)).andExpect(status().isOk());

		await().atMost(Duration.ofSeconds(2)).until(() -> a.text().contains(CHANGED));
		assertThat(a.seenAtChanged).containsExactly(1L);
		flush();
		assertThat(b.text()).doesNotContain("event: changed");
	}

	@Test
	void 반려가_실패하면_403이든_409든_보내지_않는다() throws Exception {
		join(mockMvc, bob, inviteA);
		long bobCert = id(uploadJpeg(mockMvc, bob, groupA).andReturn().getResponse().getContentAsString());
		long aliceCert = id(uploadJpeg(mockMvc, alice, groupA).andReturn().getResponse().getContentAsString());
		mockMvc.perform(post("/api/certifications/{id}/reject", bobCert).session(alice)).andExpect(status().isOk());
		long bobAgain = id(uploadJpeg(mockMvc, bob, groupA).andReturn().getResponse().getContentAsString());
		RecordingEmitter a = connect(groupA);

		// 방장이 아닌 사람(403), 방장 본인 인증(409), 이미 반려된 인증(409), 반려 기간이 지난 뒤(409).
		mockMvc.perform(post("/api/certifications/{id}/reject", aliceCert).session(bob))
			.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/certifications/{id}/reject", aliceCert).session(alice))
			.andExpect(status().isConflict());
		mockMvc.perform(post("/api/certifications/{id}/reject", bobCert).session(alice))
			.andExpect(status().isConflict());
		clock.setToday(LocalDate.of(2026, 12, 11));
		mockMvc.perform(post("/api/certifications/{id}/reject", bobAgain).session(alice))
			.andExpect(status().isConflict());

		flush();
		assertThat(a.text()).doesNotContain("event: changed");
	}

	// ---- 면제(US8) ----

	@Test
	void 면제를_신청하면_그_그룹에만_changed가_가고_받는_순간_신청이_보인다() throws Exception {
		join(mockMvc, bob, inviteA);
		ObservingEmitter a = observe(groupA, () -> exemptionRepository.count());
		RecordingEmitter b = connect(groupB);

		applyExemption(bob, "2026-11-27").andExpect(status().isCreated());

		await().atMost(Duration.ofSeconds(2)).until(() -> a.text().contains(CHANGED));
		assertThat(a.seenAtChanged).containsExactly(1L);
		flush();
		assertThat(b.text()).doesNotContain("event: changed");
	}

	@Test
	void 면제를_승인하면_changed가_가고_받는_순간_승인이_보인다() throws Exception {
		join(mockMvc, bob, inviteA);
		long request = id(applyExemption(bob, "2026-11-27").andReturn().getResponse().getContentAsString());
		ObservingEmitter a = observe(groupA, () -> exemptionRepository.findAll()
			.stream()
			.filter(e -> e.getStatus() == ExemptionStatus.APPROVED)
			.count());
		RecordingEmitter b = connect(groupB);

		mockMvc.perform(post("/api/exemptions/{id}/approve", request).session(alice)).andExpect(status().isOk());

		await().atMost(Duration.ofSeconds(2)).until(() -> a.text().contains(CHANGED));
		assertThat(a.seenAtChanged).containsExactly(1L);
		flush();
		assertThat(b.text()).doesNotContain("event: changed");
	}

	@Test
	void 면제를_거절하면_changed가_가고_받는_순간_거절이_보인다() throws Exception {
		join(mockMvc, bob, inviteA);
		long request = id(applyExemption(bob, "2026-11-27").andReturn().getResponse().getContentAsString());
		ObservingEmitter a = observe(groupA, () -> exemptionRepository.findAll()
			.stream()
			.filter(e -> e.getStatus() == ExemptionStatus.REJECTED)
			.count());

		mockMvc.perform(post("/api/exemptions/{id}/reject", request).session(alice)).andExpect(status().isOk());

		await().atMost(Duration.ofSeconds(2)).until(() -> a.text().contains(CHANGED));
		assertThat(a.seenAtChanged).containsExactly(1L);
	}

	@Test
	void 면제_신청이나_처리가_실패하면_보내지_않는다() throws Exception {
		join(mockMvc, bob, inviteA);
		long request = id(applyExemption(bob, "2026-11-27").andReturn().getResponse().getContentAsString());
		RecordingEmitter a = connect(groupA);

		// 지난 날짜(400), 사유 없음(400), 중복(409), 방장이 아닌 사람의 승인(403).
		applyExemption(bob, "2026-11-25").andExpect(status().isBadRequest());
		mockMvc.perform(post("/api/groups/{groupId}/exemptions", groupA).session(bob)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"date\":\"2026-11-28\",\"reason\":\"\"}")).andExpect(status().isBadRequest());
		applyExemption(bob, "2026-11-27").andExpect(status().isConflict());
		mockMvc.perform(post("/api/exemptions/{id}/approve", request).session(bob)).andExpect(status().isForbidden());
		// 이미 처리된 신청(409).
		mockMvc.perform(post("/api/exemptions/{id}/reject", request).session(alice)).andExpect(status().isOk());
		flush();
		RecordingEmitter afterReject = connect(groupA);
		mockMvc.perform(post("/api/exemptions/{id}/approve", request).session(alice))
			.andExpect(status().isConflict());

		flush();
		assertThat(a.text().split("event: changed", -1)).hasSize(2);
		assertThat(afterReject.text()).doesNotContain("event: changed");
	}

	private org.springframework.test.web.servlet.ResultActions applyExemption(MockHttpSession session, String date)
			throws Exception {
		return mockMvc.perform(post("/api/groups/{groupId}/exemptions", groupA).session(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"date\":\"%s\",\"reason\":\"병원 진료\"}".formatted(date)));
	}

	// ---- 정산 ----

	@Test
	void 정산은_새_벌금이_0건이어도_처리한_그룹마다_changed를_보낸다() throws Exception {
		// 두 그룹 모두 방장 혼자이고 오늘(11-26) 인증했다. 다음 날 어제까지 정산하면 새 벌금은 0건이다.
		uploadJpeg(mockMvc, alice, groupA).andExpect(status().isCreated());
		uploadJpeg(mockMvc, charlie, groupB).andExpect(status().isCreated());
		clock.set(TODAY.plusDays(1).atTime(0, 0, 5));
		RecordingEmitter a = connect(groupA);
		RecordingEmitter b = connect(groupB);

		SettlementResult result = settlementService.settleThroughYesterday();

		assertThat(result.finesCreated()).isZero();
		await().atMost(Duration.ofSeconds(2))
			.until(() -> a.text().contains(CHANGED) && b.text().contains(CHANGED));
	}

	@Test
	void 정산할_날짜가_없는_그룹에도_날짜가_바뀌었으므로_changed를_보낸다() throws Exception {
		// 내일(11-27) 시작하는 그룹. 11-27 자정 정산에서는 정산할 날이 없지만, 화면은 "시작 전"에서 "진행 중"으로 바뀌어야 한다.
		long startsTomorrow = id(createGroup(mockMvc, alice, "내일부터", "2026-11-27", "2026-12-09", 1000, null));
		clock.set(TODAY.plusDays(1).atTime(0, 0, 5));
		RecordingEmitter s = connect(startsTomorrow);

		settlementService.settleThroughYesterday();

		await().atMost(Duration.ofSeconds(2)).until(() -> s.text().contains(CHANGED));
	}

	@Test
	void 정산을_마친_뒤_받는_순간_새_벌금이_보인다() throws Exception {
		join(mockMvc, bob, inviteA);
		clock.set(TODAY.plusDays(1).atTime(0, 0, 5));
		ObservingEmitter a = observe(groupA, () -> (long) fineRepository.findByGroupIdNewestFirst(groupA).size());

		settlementService.settleThroughYesterday();

		await().atMost(Duration.ofSeconds(2)).until(() -> a.text().contains(CHANGED));
		assertThat(a.seenAtChanged).containsExactly(2L);
	}

	// ---- 시연 데이터 ----

	@Test
	void 시연_데이터를_다시_만들면_지워진_옛_시연_그룹의_연결에_changed를_보낸다() throws Exception {
		long oldDemoGroup = seed();
		RecordingEmitter old = connect(oldDemoGroup);
		RecordingEmitter other = connect(groupA);

		long newDemoGroup = seed();

		assertThat(newDemoGroup).isNotEqualTo(oldDemoGroup);
		await().atMost(Duration.ofSeconds(2)).until(() -> old.text().contains(CHANGED));
		flush();
		assertThat(other.text()).doesNotContain("event: changed");
	}

	@Test
	void 시연_계정이_구성원이던_다른_그룹에도_changed를_보낸다() throws Exception {
		seed();
		// 시연 계정(demo)으로 로그인해 앨리스의 그룹에 참여시킨다. 다시 만들면 그 구성원 자격이 지워진다.
		MockHttpSession demo = new MockHttpSession();
		mockMvc.perform(post("/api/auth/login").session(demo)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"loginId\":\"demo\",\"password\":\"demo-pass-1234\"}"))
			.andExpect(status().isOk());
		join(mockMvc, demo, inviteA);
		RecordingEmitter a = connect(groupA);

		seed();

		await().atMost(Duration.ofSeconds(2)).until(() -> a.text().contains(CHANGED));
	}

	private long seed() throws Exception {
		String body = mockMvc.perform(post("/api/admin/demo-seed").header("X-Admin-Key", KEY))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return ((Number) JsonPath.read(body, "$.groupId")).longValue();
	}

	// ---- 도우미 ----

	private RecordingEmitter connect(long groupId) {
		RecordingEmitter emitter = new RecordingEmitter();
		hub.register(groupId, emitter);
		return emitter;
	}

	private ObservingEmitter observe(long groupId, Supplier<Long> reader) {
		ObservingEmitter emitter = new ObservingEmitter(reader);
		hub.register(groupId, emitter);
		return emitter;
	}

	/** 표지 그룹에 알림을 맡기고 도착할 때까지 기다린다. 알림은 순서대로 보내므로 그 전에 맡긴 알림은 모두 처리됐다. */
	private void flush() {
		RecordingEmitter sentinel = connect(MARKERS.incrementAndGet());
		hub.publishChanged(MARKERS.get());
		await().atMost(Duration.ofSeconds(2)).until(() -> sentinel.text().contains(CHANGED));
	}

	private static Path tempDir() {
		try {
			return Files.createTempDirectory("jaksim-events-photos-");
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** changed를 받는 순간 DB를 읽어 둔다(그 시점에 커밋된 데이터가 보이는지). */
	static class ObservingEmitter extends RecordingEmitter {

		final Supplier<Long> reader;

		final List<Long> seenAtChanged = new CopyOnWriteArrayList<>();

		ObservingEmitter(Supplier<Long> reader) {
			this.reader = reader;
		}

		@Override
		public void send(Set<DataWithMediaType> items) throws IOException {
			boolean changed = items.stream().anyMatch(item -> String.valueOf(item.getData()).contains("event: changed"));
			if (changed) {
				seenAtChanged.add(reader.get());
			}
			super.send(items);
		}

	}

}
