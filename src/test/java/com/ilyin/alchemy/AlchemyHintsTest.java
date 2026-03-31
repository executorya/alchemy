package com.ilyin.alchemy;

import com.codeborne.selenide.Condition;
import io.appium.java_client.AppiumBy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.stream.Collectors;

import static com.codeborne.selenide.Selenide.$;
import static org.junit.jupiter.api.Assertions.assertEquals;

class AlchemyHintsTest extends BaseTest {
    private static final Duration WATCH_BUTTON_TIMEOUT = Duration.ofSeconds(25);
    private static final Duration HINTS_WINDOW_TIMEOUT = Duration.ofSeconds(20);

    @Test
    @DisplayName("Количество подсказок увеличивается до 4")
    void hintsShouldBecomeFour() {
        step("Нажимаем кнопку Играть");
        clickByText("Играть", "Play");

        step("Ждем загрузки игрового экрана");
        $(byText("Ежедневные задания", "Daily Tasks")).shouldBe(Condition.visible, DEFAULT_TIMEOUT);

        step("Открываем окно подсказок");
        openHintsWindow();

        String startHints = getHintsCount();
        info("Подсказок в начале: " + startHints);
        assertEquals("2", startHints, "После очистки данных в начале должно быть 2 подсказки");

        step("Пробуем получить подсказки за просмотр рекламы");
        boolean rewardReceived = tryToGetRewardFromAd();

        if (!rewardReceived) {
            step("Возвращаемся в окно подсказок и проверяем текущее значение");
            openGameActivity();
            $(byText("Ваши подсказки", "Your hints")).shouldBe(Condition.visible, HINTS_WINDOW_TIMEOUT);

            String hintsAfterAd = getHintsCount();
            info("Подсказок после возврата из рекламы: " + hintsAfterAd);

            if ("2".equals(hintsAfterAd)) {
                step("Награда не начислилась, нажимаем кнопку Получить");
                clickByText("Получить", "Receive");
            }
        }

        step("Проверяем, что количество подсказок стало равно 4");
        String finalHints = getHintsCount();
        info("Подсказок в конце: " + finalHints);
        assertEquals("4", finalHints, "Количество подсказок должно стать равно 4");
    }

    private boolean tryToGetRewardFromAd() {
        if (!waitUntil(() -> $(byText("Смотреть", "Watch")).is(Condition.visible), WATCH_BUTTON_TIMEOUT)) {
            info("Кнопка Смотреть не появилась");
            return false;
        }

        info("Нажимаем кнопку Смотреть");
        clickByText("Смотреть", "Watch");

        if (!waitUntil(this::isAdOpened, AD_OPEN_TIMEOUT)) {
            info("Рекламное окно не открылось");
            return false;
        }

        info("Рекламное окно открылось");

        // У рекламного окна нет удобного локатора, поэтому нажимаем по координатам.
        tapByRatio(0.92, 0.14);

        Instant finishTime = Instant.now().plus(AD_REWARD_TIMEOUT);
        while (Instant.now().isBefore(finishTime)) {
            if (!isAdOpened()) {
                if (!isHintsWindowOpened()) {
                    return false;
                }

                String hintsAfterReward = getHintsCount();
                info("Подсказок после рекламы: " + hintsAfterReward);
                return "4".equals(hintsAfterReward);
            }

            sleep(Duration.ofSeconds(5));
        }

        info("Реклама не закрылась за ожидаемое время");
        return false;
    }

    private void openHintsWindow() {
        // У счетчика подсказок нет текстового локатора, поэтому открываем его по координатам.
        tapByRatio(0.17, 0.13);
        $(byText("Ваши подсказки", "Your hints")).shouldBe(Condition.visible, HINTS_WINDOW_TIMEOUT);
    }

    private boolean isHintsWindowOpened() {
        return $(byText("Ваши подсказки", "Your hints")).is(Condition.visible);
    }

    private String getHintsCount() {
        return $(AppiumBy.xpath(
                "//*[" + textCondition("Ваши подсказки", "Your hints") + "]/following::android.widget.TextView[1]"
        ))
                .shouldBe(Condition.visible, HINTS_WINDOW_TIMEOUT)
                .getText();
    }

    private void clickByText(String... texts) {
        $(byText(texts)).shouldBe(Condition.visible, HINTS_WINDOW_TIMEOUT).click();
    }

    private By byText(String... texts) {
        return AppiumBy.xpath("//*[" + textCondition(texts) + "]");
    }

    private String textCondition(String... texts) {
        return Arrays.stream(texts)
                .map(text -> "@text=\"" + text.replace("\"", "\\\"") + "\"")
                .collect(Collectors.joining(" or "));
    }
}
