package info.bitrich.xchangestream.bybit;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.lang.reflect.Field;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class BybitStreamingExchangeTest {

  @Test
  void applyWebsocketRetryTimeoutHandlesMissingTradeService() throws Exception {
    BybitStreamingExchange exchange = new BybitStreamingExchange();
    BybitStreamingService marketDataService = mock(BybitStreamingService.class);
    BybitUserDataStreamingService userDataService = mock(BybitUserDataStreamingService.class);
    setField(exchange, "streamingService", marketDataService);
    setField(exchange, "streamingUserDataService", userDataService);
    // streamingUserTradeService stays null: the exchange was created without API keys

    Duration retryTimeout = Duration.ofSeconds(5);

    assertThatCode(() -> exchange.applyWebsocketRetryTimeout(retryTimeout))
        .doesNotThrowAnyException();
    verify(userDataService).setRetryDuration(retryTimeout);
  }

  private static void setField(Object target, String name, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }
}
