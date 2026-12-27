package com.homesos247.user.shift;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import com.homesos247.user.config.CloudinaryConfig;
import com.homesos247.user.shift.service.SelfiePhotoStorage;
import com.homesos247.user.shift.service.impl.CloudinarySelfiePhotoStorageImpl;
import com.homesos247.user.shift.service.impl.SelfiePhotoStorageImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class CloudinarySelfiePhotoStorageTest {

    @TempDir
    Path tempDir;

    @Test
    void saveSanitizedUploadsSanitizedJpegAndDeletesByPublicId() throws Exception {
        Cloudinary cloudinary = mock(Cloudinary.class);
        Uploader uploader = mock(Uploader.class);
        when(cloudinary.uploader()).thenReturn(uploader);

        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(img, "png", png);

        when(uploader.upload(any(byte[].class), any(Map.class)))
                .thenReturn(Map.of("secure_url", "https://res.cloudinary.com/demo/image/upload/v1/homesos247/checkins/abc-123.jpg"));
        when(uploader.destroy(eq("homesos247/checkins/abc-123"), any(Map.class)))
                .thenReturn(Map.of("result", "ok"));

        CloudinarySelfiePhotoStorageImpl storage = new CloudinarySelfiePhotoStorageImpl(cloudinary);
        String url = storage.saveSanitized(png.toByteArray());

        assertThat(url).isEqualTo("https://res.cloudinary.com/demo/image/upload/v1/homesos247/checkins/abc-123.jpg");

        ArgumentCaptor<byte[]> bytesCaptor = ArgumentCaptor.forClass(byte[].class);
        ArgumentCaptor<Map> optionsCaptor = ArgumentCaptor.forClass(Map.class);
        verify(uploader).upload(bytesCaptor.capture(), optionsCaptor.capture());
        assertThat(bytesCaptor.getValue()[0]).isEqualTo((byte) 0xFF);
        assertThat(bytesCaptor.getValue()[1]).isEqualTo((byte) 0xD8);
        assertThat(optionsCaptor.getValue())
                .containsEntry("folder", "homesos247/checkins")
                .containsEntry("type", "authenticated");

        boolean deleted = storage.deleteByRelativeUrl(url);
        assertThat(deleted).isTrue();
        ArgumentCaptor<Map> destroyOptionsCaptor = ArgumentCaptor.forClass(Map.class);
        verify(uploader).destroy(eq("homesos247/checkins/abc-123"), destroyOptionsCaptor.capture());
        assertThat(destroyOptionsCaptor.getValue()).containsEntry("type", "authenticated");

        // "not found" = ảnh đã bị xóa trước đó, vẫn coi là đã purge để job không lặp vô hạn
        when(uploader.destroy(eq("homesos247/checkins/abc-123"), any(Map.class)))
                .thenReturn(Map.of("result", "not found"));
        assertThat(storage.deleteByRelativeUrl(url)).isTrue();
    }

    @Test
    void conditionalPropertySwitchesBetweenLocalAndCloudinaryBeans() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(
                        CloudinaryConfig.class,
                        SelfiePhotoStorageImpl.class,
                        CloudinarySelfiePhotoStorageImpl.class);

        runner.withPropertyValues("app.storage.uploads-dir=" + tempDir.toString().replace("\\", "/"))
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(SelfiePhotoStorage.class);
                    assertThat(ctx).hasSingleBean(SelfiePhotoStorageImpl.class);
                    assertThat(ctx).doesNotHaveBean(Cloudinary.class);
                });

        runner.withPropertyValues(
                        "app.storage.provider=cloudinary",
                        "app.storage.cloudinary.cloud-name=demo",
                        "app.storage.cloudinary.api-key=key",
                        "app.storage.cloudinary.api-secret=secret")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(SelfiePhotoStorage.class);
                    assertThat(ctx).hasSingleBean(CloudinarySelfiePhotoStorageImpl.class);
                    assertThat(ctx).hasSingleBean(Cloudinary.class);
                    assertThat(ctx).doesNotHaveBean(SelfiePhotoStorageImpl.class);
                });
    }
}
