package com.jaksim.certification;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.jaksim.common.ApiException;
import com.jaksim.common.ErrorCode;

/**
 * 인증 사진을 서버 디스크(jaksim.photo-dir)에 무작위 이름으로 저장·읽기·삭제한다(research.md 3번).
 * 받는 형식은 파일 앞부분 바이트로 판별한다. 파일 이름이나 브라우저가 보낸 Content-Type은 믿지 않는다(FR-013).
 * 사진은 권한을 검사하는 API로만 내려 주고, 이 폴더를 정적 파일로 공개하지 않는다(FR-010).
 */
@Component
public class PhotoStorage {

	/** FR-013의 허용 크기. application.yml의 spring.servlet.multipart.max-file-size와 같은 값이다. */
	static final long MAX_BYTES = 10L * 1024 * 1024;

	/** 형식 판별에 필요한 앞부분 길이(WebP: "RIFF" + 크기 4바이트 + "WEBP"). */
	private static final int HEAD_LENGTH = 12;

	private final Path photoDir;

	public PhotoStorage(@Value("${jaksim.photo-dir}") Path photoDir) {
		this.photoDir = photoDir.toAbsolutePath().normalize();
	}

	/**
	 * 사진을 저장한다. JPEG·PNG·WebP가 아니면 400, 10MB를 넘으면 413이고, 어느 쪽이든 파일을 남기지 않는다.
	 */
	public StoredPhoto save(InputStream in) {
		try {
			byte[] head = in.readNBytes(HEAD_LENGTH);
			PhotoType type = PhotoType.detect(head);
			if (type == null) {
				throw new ApiException(ErrorCode.INVALID_INPUT, "JPEG, PNG, WebP 사진만 올릴 수 있어요.");
			}
			Files.createDirectories(photoDir);
			String fileName = UUID.randomUUID().toString().replace("-", "") + type.extension;
			Path target = photoDir.resolve(fileName);
			try (OutputStream out = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW)) {
				out.write(head);
				copyWithLimit(in, out, head.length);
			}
			catch (IOException | RuntimeException e) {
				Files.deleteIfExists(target);
				throw e;
			}
			return new StoredPhoto(fileName, type.contentType);
		}
		catch (IOException e) {
			throw new UncheckedIOException("사진을 저장하지 못했어요.", e);
		}
	}

	private static void copyWithLimit(InputStream in, OutputStream out, long alreadyWritten) throws IOException {
		long total = alreadyWritten;
		byte[] buffer = new byte[64 * 1024];
		int read;
		while ((read = in.read(buffer)) != -1) {
			total += read;
			if (total > MAX_BYTES) {
				throw new ApiException(ErrorCode.FILE_TOO_LARGE);
			}
			out.write(buffer, 0, read);
		}
	}

	/** 저장한 사진을 읽는다. 없거나 저장 폴더 밖을 가리키는 이름이면 404. */
	public byte[] read(String fileName) {
		try {
			return Files.readAllBytes(resolve(fileName));
		}
		catch (NoSuchFileException e) {
			throw photoNotFound();
		}
		catch (IOException e) {
			throw new UncheckedIOException("사진을 읽지 못했어요.", e);
		}
	}

	/** 저장한 사진을 지운다. 이미 없으면 아무것도 하지 않는다. */
	public void delete(String fileName) {
		try {
			Files.deleteIfExists(resolve(fileName));
		}
		catch (IOException e) {
			throw new UncheckedIOException("사진을 지우지 못했어요.", e);
		}
	}

	private Path resolve(String fileName) {
		Path path = photoDir.resolve(fileName).normalize();
		if (!path.getParent().equals(photoDir)) {
			throw photoNotFound();
		}
		return path;
	}

	private static ApiException photoNotFound() {
		return new ApiException(ErrorCode.NOT_FOUND, "사진을 찾을 수 없어요.");
	}

	private enum PhotoType {

		JPEG("image/jpeg", ".jpg"),
		PNG("image/png", ".png"),
		WEBP("image/webp", ".webp");

		private static final byte[] JPEG_MAGIC = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF };
		private static final byte[] PNG_MAGIC = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A };
		private static final byte[] RIFF = { 'R', 'I', 'F', 'F' };
		private static final byte[] WEBP_MAGIC = { 'W', 'E', 'B', 'P' };

		final String contentType;
		final String extension;

		PhotoType(String contentType, String extension) {
			this.contentType = contentType;
			this.extension = extension;
		}

		/** 앞부분 바이트로 형식을 판별한다. 받지 않는 형식이면 null. */
		static PhotoType detect(byte[] head) {
			if (startsWith(head, 0, JPEG_MAGIC)) {
				return JPEG;
			}
			if (startsWith(head, 0, PNG_MAGIC)) {
				return PNG;
			}
			if (startsWith(head, 0, RIFF) && startsWith(head, 8, WEBP_MAGIC)) {
				return WEBP;
			}
			return null;
		}

		private static boolean startsWith(byte[] data, int offset, byte[] magic) {
			if (data.length < offset + magic.length) {
				return false;
			}
			for (int i = 0; i < magic.length; i++) {
				if (data[offset + i] != magic[i]) {
					return false;
				}
			}
			return true;
		}

	}

}
