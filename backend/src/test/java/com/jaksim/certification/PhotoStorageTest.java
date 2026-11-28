package com.jaksim.certification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.jaksim.common.ApiException;
import com.jaksim.common.ErrorCode;

/** FR-013: 파일 앞부분 바이트로 JPEG·PNG·WebP만 받는다. 저장 이름은 무작위다. */
class PhotoStorageTest {

	static final int TEN_MB = 10 * 1024 * 1024;

	@TempDir
	Path tempDir;

	Path photoDir;

	PhotoStorage storage;

	@BeforeEach
	void setUp() {
		// 아직 없는 폴더를 주어도 처음 저장할 때 만든다.
		photoDir = tempDir.resolve("photos");
		storage = new PhotoStorage(photoDir);
	}

	static byte[] jpeg() {
		return withTail(new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F' });
	}

	static byte[] png() {
		return withTail(new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D });
	}

	static byte[] webp() {
		return withTail(new byte[] { 'R', 'I', 'F', 'F', 0x24, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' ' });
	}

	private static byte[] withTail(byte[] head) {
		byte[] data = Arrays.copyOf(head, head.length + 100);
		Arrays.fill(data, head.length, data.length, (byte) 7);
		return data;
	}

	private long fileCount() throws IOException {
		if (!Files.exists(photoDir)) {
			return 0;
		}
		try (Stream<Path> files = Files.list(photoDir)) {
			return files.count();
		}
	}

	private void assertInvalid(byte[] data) throws IOException {
		assertThatThrownBy(() -> storage.save(new ByteArrayInputStream(data)))
			.isInstanceOfSatisfying(ApiException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
		assertThat(fileCount()).as("거부한 파일은 남지 않는다").isZero();
	}

	@Test
	void JPEG는_image_jpeg로_저장되고_내용이_그대로다() throws IOException {
		byte[] data = jpeg();
		StoredPhoto stored = storage.save(new ByteArrayInputStream(data));

		assertThat(stored.contentType()).isEqualTo("image/jpeg");
		assertThat(Files.readAllBytes(photoDir.resolve(stored.fileName()))).isEqualTo(data);
	}

	@Test
	void PNG는_image_png로_저장된다() throws IOException {
		StoredPhoto stored = storage.save(new ByteArrayInputStream(png()));
		assertThat(stored.contentType()).isEqualTo("image/png");
		assertThat(fileCount()).isEqualTo(1);
	}

	@Test
	void WebP는_image_webp로_저장된다() throws IOException {
		StoredPhoto stored = storage.save(new ByteArrayInputStream(webp()));
		assertThat(stored.contentType()).isEqualTo("image/webp");
		assertThat(fileCount()).isEqualTo(1);
	}

	@Test
	void 사진이_아닌_텍스트_파일은_400이고_파일이_남지_않는다() throws IOException {
		assertInvalid("이것은 사진이 아니에요. 그냥 글자예요.".getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void 빈_파일은_400이다() throws IOException {
		assertInvalid(new byte[0]);
	}

	@Test
	void 앞부분이_짧아_판별할_수_없는_파일은_400이다() throws IOException {
		assertInvalid(new byte[] { (byte) 0xFF, (byte) 0xD8 });
	}

	@Test
	void RIFF로_시작해도_WEBP가_아니면_400이다() throws IOException {
		assertInvalid(withTail(new byte[] { 'R', 'I', 'F', 'F', 0x24, 0, 0, 0, 'W', 'A', 'V', 'E' }));
	}

	@Test
	void GIF는_받지_않는다() throws IOException {
		assertInvalid(withTail("GIF89a".getBytes(StandardCharsets.US_ASCII)));
	}

	@Test
	void 파일_이름은_매번_다른_무작위_이름이다() throws IOException {
		String first = storage.save(new ByteArrayInputStream(jpeg())).fileName();
		String second = storage.save(new ByteArrayInputStream(jpeg())).fileName();

		assertThat(first).isNotEqualTo(second);
		assertThat(first).matches("^[0-9a-f]{32}\\.jpg$");
		assertThat(storage.save(new ByteArrayInputStream(png())).fileName()).endsWith(".png");
		assertThat(storage.save(new ByteArrayInputStream(webp())).fileName()).endsWith(".webp");
	}

	@Test
	void 정확히_10MB는_받는다() throws IOException {
		byte[] data = Arrays.copyOf(jpeg(), TEN_MB);
		StoredPhoto stored = storage.save(new ByteArrayInputStream(data));
		assertThat(Files.size(photoDir.resolve(stored.fileName()))).isEqualTo(TEN_MB);
	}

	@Test
	void 크기가_10MB를_넘으면_413이고_파일이_남지_않는다() throws IOException {
		byte[] data = Arrays.copyOf(jpeg(), TEN_MB + 1);
		assertThatThrownBy(() -> storage.save(new ByteArrayInputStream(data)))
			.isInstanceOfSatisfying(ApiException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_TOO_LARGE));
		assertThat(fileCount()).isZero();
	}

	@Test
	void 저장한_사진을_읽을_수_있다() throws IOException {
		byte[] data = png();
		StoredPhoto stored = storage.save(new ByteArrayInputStream(data));
		assertThat(storage.read(stored.fileName())).isEqualTo(data);
	}

	@Test
	void 없는_파일을_읽으면_404다() {
		assertThatThrownBy(() -> storage.read("0123456789abcdef0123456789abcdef.jpg"))
			.isInstanceOfSatisfying(ApiException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
	}

	@Test
	void 저장_폴더_밖을_가리키는_이름은_읽지_않는다() throws IOException {
		Files.writeString(tempDir.resolve("secret.txt"), "비밀");
		assertThatThrownBy(() -> storage.read("../secret.txt"))
			.isInstanceOfSatisfying(ApiException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
	}

	@Test
	void 지우면_파일이_없어지고_없는_파일을_지워도_오류가_나지_않는다() throws IOException {
		StoredPhoto stored = storage.save(new ByteArrayInputStream(jpeg()));
		storage.delete(stored.fileName());
		assertThat(fileCount()).isZero();

		storage.delete(stored.fileName());
	}

}
