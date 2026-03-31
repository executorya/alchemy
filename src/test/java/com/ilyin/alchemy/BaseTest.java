package com.ilyin.alchemy;

import com.codeborne.selenide.Configuration;
import com.codeborne.selenide.WebDriverRunner;
import io.appium.java_client.android.AndroidDriver;
import io.appium.java_client.android.options.UiAutomator2Options;
import io.appium.java_client.service.local.AppiumDriverLocalService;
import io.appium.java_client.service.local.AppiumServiceBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestInfo;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.interactions.Pause;
import org.openqa.selenium.interactions.PointerInput;
import org.openqa.selenium.interactions.Sequence;

import java.io.File;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static com.codeborne.selenide.Selenide.closeWebDriver;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class BaseTest {
    protected static final String DEVICE_NAME = "emulator-5554";
    protected static final String APP_PACKAGE = "com.ilyin.alchemy";
    protected static final String APP_ACTIVITY = "com.ilyin.app_google_core.GoogleAppActivity";
    protected static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);
    protected static final Duration AD_OPEN_TIMEOUT = Duration.ofSeconds(20);
    protected static final Duration AD_REWARD_TIMEOUT = Duration.ofSeconds(110);

    private static AppiumDriverLocalService service;

    protected AndroidDriver driver;

    private final AtomicInteger stepCounter = new AtomicInteger();

    @BeforeAll
    static void beforeAll() {
        service = buildAppiumService();
        service.start();
        assertTrue(service.isRunning(), "Appium server не был запущен");
    }

    @BeforeEach
    void setUp(TestInfo testInfo) {
        Configuration.timeout = DEFAULT_TIMEOUT.toMillis();
        Configuration.screenshots = false;
        Configuration.savePageSource = false;
        Configuration.reportsFolder = "target/selenide-reports";
        Configuration.downloadsFolder = "target/downloads";

        stepCounter.set(0);
        System.out.println("Запуск теста: " + testInfo.getDisplayName());

        clearAppData();

        driver = new AndroidDriver(service.getUrl(), createOptions());
        driver.manage().timeouts().implicitlyWait(Duration.ZERO);
        WebDriverRunner.setWebDriver(driver);
    }

    @AfterEach
    void tearDown() {
        closeWebDriver();
    }

    @AfterAll
    static void afterAll() {
        if (service != null && service.isRunning()) {
            service.stop();
        }
    }

    protected void step(String text) {
        System.out.println("Шаг " + stepCounter.incrementAndGet() + ". " + text);
    }

    protected void info(String text) {
        System.out.println("  " + text);
    }

    protected boolean waitUntil(BooleanSupplier condition, Duration timeout) {
        long finishTime = System.currentTimeMillis() + timeout.toMillis();

        while (System.currentTimeMillis() < finishTime) {
            if (condition.getAsBoolean()) {
                return true;
            }

            sleep(Duration.ofSeconds(1));
        }

        return false;
    }

    protected boolean isAdOpened() {
        return "com.yandex.mobile.ads.common.AdActivity".equals(driver.currentActivity());
    }

    protected void openGameActivity() {
        runCommand(List.of(resolveAdbPath(), "shell", "am", "start", "-n", APP_PACKAGE + "/" + APP_ACTIVITY));
    }

    protected void tapByRatio(double xRatio, double yRatio) {
        Dimension size = driver.manage().window().getSize();
        int x = (int) Math.round(size.getWidth() * xRatio);
        int y = (int) Math.round(size.getHeight() * yRatio);

        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
        Sequence tap = new Sequence(finger, 1)
                .addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), x, y))
                .addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()))
                .addAction(new Pause(finger, Duration.ofMillis(120)))
                .addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()));

        driver.perform(List.of(tap));
    }

    protected void sleep(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Поток был прерван во время ожидания", e);
        }
    }

    private UiAutomator2Options createOptions() {
        return new UiAutomator2Options()
                .setAutomationName("UiAutomator2")
                .setPlatformName("Android")
                .setDeviceName(DEVICE_NAME)
                .setUdid(DEVICE_NAME)
                .setAppPackage(APP_PACKAGE)
                .setAppActivity(APP_ACTIVITY)
                .setNoReset(false)
                .setAutoGrantPermissions(true)
                .amend("newCommandTimeout", 300)
                .amend("enforceXPath1", true)
                .amend("appWaitActivity", APP_ACTIVITY + ",com.yandex.mobile.ads.common.AdActivity")
                .amend("ignoreHiddenApiPolicyError", true);
    }

    private static AppiumDriverLocalService buildAppiumService() {
        String sdkPath = resolveAndroidSdkPath();
        Map<String, String> environment = new HashMap<>(System.getenv());
        environment.put("ANDROID_HOME", sdkPath);
        environment.put("ANDROID_SDK_ROOT", sdkPath);

        return AppiumDriverLocalService.buildService(new AppiumServiceBuilder()
                .usingDriverExecutable(resolveNodeExecutable())
                .withAppiumJS(resolveAppiumJs())
                .withIPAddress("127.0.0.1")
                .usingPort(findFreePort())
                .withEnvironment(environment)
                .withTimeout(Duration.ofSeconds(120)));
    }

    private static String resolveAndroidSdkPath() {
        String sdkRoot = System.getenv("ANDROID_SDK_ROOT");
        if (sdkRoot != null && !sdkRoot.isBlank()) {
            return sdkRoot;
        }

        String androidHome = System.getenv("ANDROID_HOME");
        if (androidHome != null && !androidHome.isBlank()) {
            return androidHome;
        }

        File defaultSdk = new File(System.getProperty("user.home"), "AppData\\Local\\Android\\Sdk");
        if (defaultSdk.isDirectory()) {
            return defaultSdk.getAbsolutePath();
        }

        throw new IllegalStateException(
                "Не удалось найти Android SDK. Проверьте путь AppData\\Local\\Android\\Sdk " +
                        "или переменные ANDROID_HOME / ANDROID_SDK_ROOT."
        );
    }

    private String resolveAdbPath() {
        File adbFile = new File(resolveAndroidSdkPath(), "platform-tools\\adb.exe");
        if (adbFile.isFile()) {
            return adbFile.getAbsolutePath();
        }

        return "adb";
    }

    private static File resolveNodeExecutable() {
        File nodeFile = new File("C:\\Program Files\\nodejs\\node.exe");
        if (nodeFile.isFile()) {
            return nodeFile;
        }

        throw new IllegalStateException("Не найден node.exe по пути C:\\Program Files\\nodejs\\node.exe");
    }

    private static File resolveAppiumJs() {
        File appiumFile = new File(System.getProperty("user.home"), "AppData\\Roaming\\npm\\node_modules\\appium\\index.js");
        if (appiumFile.isFile()) {
            return appiumFile;
        }

        throw new IllegalStateException(
                "Не найден Appium по пути AppData\\Roaming\\npm\\node_modules\\appium\\index.js"
        );
    }

    private static int findFreePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось найти свободный порт для Appium", e);
        }
    }

    private void clearAppData() {
        runCommand(List.of(resolveAdbPath(), "shell", "pm", "clear", APP_PACKAGE));
    }

    private void runCommand(List<String> command) {
        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.redirectErrorStream(true);

        try {
            Process process = processBuilder.start();
            boolean finished = process.waitFor(45, TimeUnit.SECONDS);
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();

            if (!finished) {
                process.destroyForcibly();
                throw new IllegalStateException("Команда выполнялась слишком долго: " + String.join(" ", command));
            }

            if (process.exitValue() != 0) {
                throw new IllegalStateException(
                        "Ошибка при выполнении команды: " + String.join(" ", command) + System.lineSeparator() + output
                );
            }
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось выполнить команду: " + String.join(" ", command), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Выполнение команды было прервано", e);
        }
    }
}
