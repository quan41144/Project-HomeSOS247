package com.homesos247.user.staff;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import com.homesos247.user.config.CloudinaryConfig;
import com.homesos247.user.staff.service.AvatarPhotoStorage;
import com.homesos247.user.staff.service.impl.CloudinaryAvatarPhotoStorageImpl;
import com.homesos247.user.staff.service.impl.LocalAvatarPhotoStorageImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AvatarPhotoStorageTest {

    @TempDir
    Path tempDir;

    @Test
    void localStorageSavesSanitizedAndDeletesByUrl() throws Exception {
        LocalAvatarPhotoStorageImpl storage = new LocalAvatarPhotoStorageImpl(tempDir.toString());
        byte[] png = samplePng();

        String url = storage.saveSanitized(png);
        assertThat(url).startsWith("/uploads/avatars/").endsWith(".jpg");

        String fileName = url.substring("/uploads/avatars/".length());
        Path saved = tempDir.resolve("avatars").resolve(fileName);
        assertThat(Files.exists(saved)).isTrue();

        assertThat(storage.deleteByUrl(url)).isTrue();
        assertThat(Files.exists(saved)).isFalse();
    }

    @Test
    void cloudinaryStorageUploadsAndDestroysByPublicId() throws Exception {
        Cloudinary cloudinary = mock(Cloudinary.class);
        Uploader uploader = mock(Uploader.class);
        when(cloudinary.uploader()).thenReturn(uploader);

        when(uploader.upload(any(byte[].class), any(Map.class)))
                .thenReturn(Map.of("secure_url", "https://res.cloudinary.com/demo/image/upload/v1/homesos247/avatars/avt-1.jpg"));
        when(uploader.destroy(eq("homesos247/avatars/avt-1"), any(Map.class)))
                .thenReturn(Map.of("result", "ok"));

        CloudinaryAvatarPhotoStorageImpl storage = new CloudinaryAvatarPhotoStorageImpl(cloudinary);
        String url = storage.saveSanitized(samplePng());

        assertThat(url).isEqualTo("https://res.cloudinary.com/demo/image/upload/v1/homesos247/avatars/avt-1.jpg");
        assertThat(storage.deleteByUrl(url)).isTrue();
        verify(uploader).destroy(eq("homesos247/avatars/avt-1"), any(Map.class));
    }

    @Test
    void conditionalPropertySwitchesAvatarStorageBeans() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(
                        CloudinaryConfig.class,
                        LocalAvatarPhotoStorageImpl.class,
                        CloudinaryAvatarPhotoStorageImpl.class);

        runner.withPropertyValues("app.storage.uploads-dir=" + tempDir.toString().replace("\\", "/"))
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(AvatarPhotoStorage.class);
                    assertThat(ctx).hasSingleBean(LocalAvatarPhotoStorageImpl.class);
                    assertThat(ctx).doesNotHaveBean(CloudinaryAvatarPhotoStorageImpl.class);
                });

        runner.withPropertyValues(
                        "app.storage.provider=cloudinary",
                        "app.storage.cloudinary.cloud-name=demo",
                        "app.storage.cloudinary.api-key=key",
                        "app.storage.cloudinary.api-secret=secret")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(AvatarPhotoStorage.class);
                    assertThat(ctx).hasSingleBean(CloudinaryAvatarPhotoStorageImpl.class);
                    assertThat(ctx).doesNotHaveBean(LocalAvatarPhotoStorageImpl.class);
                });
    }

    private byte[] samplePng() throws Exception {
        BufferedImage img = new BufferedImage(12, 12, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);
        return baos.toByteArray();
    }
}
