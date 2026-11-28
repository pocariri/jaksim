package com.jaksim.realtime;

/**
 * 그룹의 상태가 바뀌었다는 알림(contracts/api.md "실시간 알림 (SSE)"). 그룹의 상태를 바꾸는 트랜잭션 안에서
 * ApplicationEventPublisher로 발행한다. 커밋된 뒤에만 GroupChangedListener가 그 그룹의 연결에 changed를 보낸다.
 * 반려(US6), 면제 신청·승인·거절(US8)도 같은 방법으로 발행한다.
 */
public record GroupChangedEvent(Long groupId) {
}
