package dev.prumo.check;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class CheckPropertiesTest {

    @Test
    void rejectsLimitsThatWouldStallOrBreakTheCheck() {
        assertThatThrownBy(() -> new CheckProperties(50, 0, Duration.ofSeconds(15)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CheckProperties(0, 8, Duration.ofSeconds(15)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CheckProperties(50, 8, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CheckProperties(50, 8, Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatCode(() -> new CheckProperties(50, 8, Duration.ofSeconds(15))).doesNotThrowAnyException();
    }
}
