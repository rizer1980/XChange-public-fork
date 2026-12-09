package org.knowm.xchange.okex;

import static org.assertj.core.api.Assertions.assertThat;
import static org.knowm.xchange.okex.dto.OkexInstType.SPOT;
import static org.knowm.xchange.okex.dto.OkexInstType.SWAP;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.derivative.FuturesContract;
import org.knowm.xchange.dto.account.Fee;
import org.knowm.xchange.dto.meta.ExchangeMetaData;
import org.knowm.xchange.dto.meta.InstrumentMetaData;
import org.knowm.xchange.dto.meta.InstrumentStatus;
import org.knowm.xchange.okex.dto.OkexResponse;
import org.knowm.xchange.okex.dto.account.OkexSetPositionModeRequest;
import org.knowm.xchange.okex.dto.account.OkexSetPositionModeResponse;
import org.knowm.xchange.okex.dto.account.OkexTradeFee;
import org.knowm.xchange.okex.dto.marketdata.OkexInstrument;
import org.knowm.xchange.utils.OrderValuesHelper;

class OkexAdapterTest {
  @Test
  void adaptTradingFee() throws Exception {
    ObjectMapper mapper = new ObjectMapper();
    mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    InputStream is = OkexAdapterTest.class.getResourceAsStream("/getFeeRatesSpot.json5");
    OkexTradeFee okexSpotTradeFee =
        mapper
            .readValue(is, new TypeReference<OkexResponse<List<OkexTradeFee>>>() {})
            .getData()
            .get(0);
    assertThat(OkexAdapters.adaptTradingFee(okexSpotTradeFee, SPOT, new CurrencyPair("USDT/SGD")))
        .isEqualTo(new Fee(new BigDecimal("0.0005"), new BigDecimal("0.0007")));
    assertThat(OkexAdapters.adaptTradingFee(okexSpotTradeFee, SPOT, new CurrencyPair("OKB/BTC")))
        .isEqualTo(new Fee(new BigDecimal("0.0005"), new BigDecimal("0.0007")));
    assertThat(OkexAdapters.adaptTradingFee(okexSpotTradeFee, SPOT, new CurrencyPair("USDC/USDT")))
        .isEqualTo(new Fee(new BigDecimal("0.0008"), new BigDecimal("0.001")));
    assertThat(OkexAdapters.adaptTradingFee(okexSpotTradeFee, SPOT, new CurrencyPair("EUR/USDT")))
        .isEqualTo(new Fee(new BigDecimal("0.0008"), new BigDecimal("0.001")));

    is = OkexAdapterTest.class.getResourceAsStream("/getFeeRatesSwap.json5");
    OkexTradeFee okexSwapTradeFee =
        mapper
            .readValue(is, new TypeReference<OkexResponse<List<OkexTradeFee>>>() {})
            .getData()
            .get(0);
    assertThat(
            OkexAdapters.adaptTradingFee(
                okexSwapTradeFee, SWAP, new FuturesContract("BTC/USDT/SWAP")))
        .isEqualTo(new Fee(new BigDecimal("0.0002"), new BigDecimal("0.0005")));
    assertThat(
            OkexAdapters.adaptTradingFee(
                okexSwapTradeFee, SWAP, new FuturesContract("BTC/USDT/SWAP")))
        .isEqualTo(new Fee(new BigDecimal("0.0002"), new BigDecimal("0.0005")));
    assertThat(
            OkexAdapters.adaptTradingFee(
                okexSwapTradeFee, SWAP, new FuturesContract("USDC/USDT/SWAP")))
        .isEqualTo(new Fee(new BigDecimal("0.0002"), new BigDecimal("0.0005")));
    // currently no USD support in OKX swap
    //    assertThat(OkexAdapters.adaptTradingFee(okexSwapTradeFee,SWAP, new
    // FuturesContract("BTC/USD/SWAP")))
    //        .isEqualTo(new Fee(new BigDecimal("-0.0002"),new BigDecimal("-0.0005")));
  }

  @Test
  void testSetPositionModeSerializationAndDeserialization() throws Exception {
    ObjectMapper mapper = new ObjectMapper();
    mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    OkexSetPositionModeRequest request =
        OkexSetPositionModeRequest.builder().posMode("long_short_mode").build();
    String jsonRequest = mapper.writeValueAsString(request);
    assertThat(jsonRequest).contains("\"posMode\":\"long_short_mode\"");

    String jsonResponse =
        "{\"code\":\"0\",\"msg\":\"\",\"data\":[{\"posMode\":\"long_short_mode\"}]}";
    OkexResponse<List<OkexSetPositionModeResponse>> response =
        mapper.readValue(
            jsonResponse, new TypeReference<OkexResponse<List<OkexSetPositionModeResponse>>>() {});
    assertThat(response.isSuccess()).isTrue();
    assertThat(response.getData()).hasSize(1);
    assertThat(response.getData().get(0).getPosMode()).isEqualTo("long_short_mode");
  }

  @Test
  void adaptInstrumentStateLiveWithEmptyExpiryLeavesDatesNull() throws Exception {
    InstrumentMetaData metaData = adaptSingleInstrument("BTC-USDT", "SPOT", "live", "", "");
    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.TRADING);
    assertThat(metaData.getListingDate()).isNull();
    assertThat(metaData.getExpirationDate()).isNull();
    assertThat(metaData.getDelistingDate()).isNull();
  }

  @Test
  void adaptInstrumentStatePostOnly() throws Exception {
    InstrumentMetaData metaData =
        adaptSingleInstrument("BTC-USDT", "SPOT", "post_only", "1704067200000", "");
    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.TRADING);
  }

  @Test
  void adaptInstrumentStatePreopen() throws Exception {
    InstrumentMetaData metaData =
        adaptSingleInstrument("BTC-USDT", "SPOT", "preopen", "1767225600000", "");
    assertThat(metaData.getStatus()).isEqualTo(InstrumentStatus.PENDING_LISTING);
    assertThat(metaData.getListingDate()).isEqualTo(Instant.ofEpochMilli(1767225600000L));
  }

  @Test
  void adaptFuturesExpiryTimeBecomesExpirationDate() throws Exception {
    InstrumentMetaData metaData =
        adaptSingleInstrument(
            "BTC-USDT-260327", "FUTURES", "live", "1704067200000", "1798761600000");
    assertThat(metaData.getExpirationDate()).isEqualTo(Instant.ofEpochMilli(1798761600000L));
    assertThat(metaData.getDelistingDate()).isNull();
  }

  @Test
  void adaptSpotExpiryTimeBecomesDelistingDate() throws Exception {
    InstrumentMetaData metaData =
        adaptSingleInstrument("BTC-USDT", "SPOT", "live", "1704067200000", "1798761600000");
    assertThat(metaData.getDelistingDate()).isEqualTo(Instant.ofEpochMilli(1798761600000L));
    assertThat(metaData.getExpirationDate()).isNull();
  }

  @Test
  void adaptExchangeMetaDataIncludesSuspendedInstrument() throws Exception {
    OkexInstrument instrument = parseInstrument("BTC-USDT", "SPOT", "suspend", "1704067200000", "");
    ExchangeMetaData exchangeMetaData =
        OkexAdapters.adaptToExchangeMetaData(List.of(instrument), null);
    assertThat(exchangeMetaData.getInstruments()).containsKey(new CurrencyPair("BTC/USDT"));
    assertThat(exchangeMetaData.getInstruments().get(new CurrencyPair("BTC/USDT")).getStatus())
        .isEqualTo(InstrumentStatus.HALTED);
  }

  @Test
  void adaptExchangeMetaDataSkipsUnparseableInstrumentId() throws Exception {
    OkexInstrument instrument = parseInstrument("BTC-USDT-260327-10000", "OPTION", "live", "", "");
    assertThat(OkexAdapters.adaptOkexInstrumentId(instrument.getInstrumentId())).isNull();
    assertThat(OkexAdapters.adaptToExchangeMetaData(List.of(instrument), null).getInstruments())
        .isEmpty();
  }

  @Test
  void indexInstIdCodesSkipsUnparseableInstrumentIds() throws Exception {
    OkexInstrument valid =
        parseJsonInstrument(
            "{\"instId\":\"BTC-USDT\",\"instType\":\"SPOT\",\"state\":\"live\",\"instIdCode\":\"1\"}");
    OkexInstrument unparseable =
        parseJsonInstrument(
            "{\"instId\":\"BTC-USDT-260327-10000\",\"instType\":\"OPTION\",\"state\":\"live\","
                + "\"instIdCode\":\"2\"}");
    OkexAdapters.indexInstIdCodes(List.of(valid, unparseable));
    assertThat(OkexAdapters.instrumentToInstrumentIdMap).doesNotContainKey(null);
    assertThat(OkexAdapters.instrumentToInstrumentIdMap)
        .containsEntry(new CurrencyPair("BTC/USDT"), 1L);
  }

  @Test
  void adaptPriceDecimalsForNonPowerOfTenTick() throws Exception {
    InstrumentMetaData md = adaptSingleInstrument("BTC-USDT", "SPOT", "live", "", "", "0.05");
    assertThat(md.getPriceScale()).isEqualTo(2);
    assertThat(md.getPriceStepSize()).isEqualByComparingTo(new BigDecimal("0.05"));
  }

  @Test
  void adaptPriceDecimalsForIntegerTick() throws Exception {
    InstrumentMetaData md = adaptSingleInstrument("BTC-USDT", "SPOT", "live", "", "", "5");
    assertThat(md.getPriceScale()).isEqualTo(0);
    assertThat(md.getPriceStepSize()).isEqualByComparingTo(new BigDecimal("5"));
  }

  @Test
  void adaptPriceDecimalsForSmallestTick() throws Exception {
    InstrumentMetaData md =
        adaptSingleInstrument("BTC-USDT", "SPOT", "live", "", "", "0.000000000001");
    assertThat(md.getPriceScale()).isEqualTo(12);
    assertThat(md.getPriceStepSize()).isEqualByComparingTo(new BigDecimal("0.000000000001"));
  }

  private static InstrumentMetaData adaptSingleInstrument(
      String instId, String instType, String state, String listTime, String expTime)
      throws Exception {
    return adaptSingleInstrument(instId, instType, state, listTime, expTime, "0.1");
  }

  @Test
  void volumeScaleMatchesSpotLotSize() throws Exception {
    OkexInstrument instrument =
        parseInstrument("BTC-PLN", "SPOT", "live", "", "", "0.00001", "0.00000001", "0.1", null);
    InstrumentMetaData md = adaptSingleInstrument(instrument);
    assertThat(md.getVolumeScale()).isEqualTo(8);
    assertThat(md.getAmountStepSize()).isEqualByComparingTo(new BigDecimal("0.00000001"));
    assertThat(new OrderValuesHelper(md).adjustAmount(new BigDecimal("0.00000003")))
        .isEqualByComparingTo(new BigDecimal("0.00000003"));
  }

  @Test
  void volumeScaleMatchesConvertedSwapLotSize() throws Exception {
    OkexInstrument instrument =
        parseInstrument("DOGE-USDT-SWAP", "SWAP", "live", "", "", "0.01", "0.01", "0.1", "1000");
    InstrumentMetaData md = adaptSingleInstrument(instrument);
    assertThat(md.getMinimumAmount()).isEqualByComparingTo(new BigDecimal("10"));
    assertThat(md.getVolumeScale()).isEqualTo(0);
    assertThat(md.getAmountStepSize()).isEqualByComparingTo(new BigDecimal("10"));
    assertThat(new OrderValuesHelper(md).adjustAmount(new BigDecimal("12")))
        .isEqualByComparingTo(new BigDecimal("10"));
  }

  @Test
  void adaptMissingStateLeavesStatusUnset() throws Exception {
    String json =
        "{\"instId\":\"BTC-USDT\",\"instType\":\"SPOT\",\"listTime\":\"\",\"expTime\":\"\","
            + "\"minSz\":\"0.01\",\"lotSz\":\"0.01\",\"tickSz\":\"0.1\"}";
    OkexInstrument instrument = parseJsonInstrument(json);
    assertThat(instrument.getState()).isNull();
    InstrumentMetaData md = adaptSingleInstrument(instrument);
    assertThat(md.getStatus()).isNull();
  }

  @Test
  void mapUnknownReportedStateToUnknown() {
    assertThat(OkexAdapters.mapOkexStatus("some_future_state")).isEqualTo(InstrumentStatus.UNKNOWN);
  }

  @Test
  void adaptExpiredStateMapsToDelisted() throws Exception {
    InstrumentMetaData md = adaptSingleInstrument("BTC-USDT", "SPOT", "expired", "", "");
    assertThat(md.getStatus()).isEqualTo(InstrumentStatus.DELISTED);
  }

  static Stream<Arguments> okxStatusRows() {
    return Stream.of(
        Arguments.of("live", InstrumentStatus.TRADING),
        Arguments.of("post_only", InstrumentStatus.TRADING),
        Arguments.of("suspend", InstrumentStatus.HALTED),
        Arguments.of("rebase", InstrumentStatus.HALTED),
        Arguments.of("preopen", InstrumentStatus.PENDING_LISTING),
        Arguments.of("settling", InstrumentStatus.DELISTING),
        Arguments.of("delivering", InstrumentStatus.DELISTING),
        Arguments.of("delisting", InstrumentStatus.DELISTING),
        Arguments.of("expired", InstrumentStatus.DELISTED),
        Arguments.of("test", InstrumentStatus.UNKNOWN),
        Arguments.of("some_future_state", InstrumentStatus.UNKNOWN));
  }

  @ParameterizedTest
  @MethodSource("okxStatusRows")
  void mapAllOkxStatuses(String state, InstrumentStatus expected) throws Exception {
    InstrumentMetaData md = adaptSingleInstrument("BTC-USDT", "SPOT", state, "", "");
    assertThat(md.getStatus()).isEqualTo(expected);
  }

  @Test
  void zeroExpirySentinelLeavesDatesNull() throws Exception {
    InstrumentMetaData md = adaptSingleInstrument("BTC-USDT", "SPOT", "live", "", "0");
    assertThat(md.getListingDate()).isNull();
    assertThat(md.getDelistingDate()).isNull();
  }

  @Test
  void negativeDateSentinelsLeaveDatesNull() throws Exception {
    InstrumentMetaData md = adaptSingleInstrument("BTC-USDT", "SPOT", "live", "-1", "-1");
    assertThat(md.getListingDate()).isNull();
    assertThat(md.getDelistingDate()).isNull();
  }

  @Test
  void malformedNumericFieldsSkipTheInstrumentInsteadOfFailing() throws Exception {
    String json =
        "{\"instId\":\"BTC-USDT\",\"instType\":\"SPOT\",\"state\":\"live\","
            + "\"listTime\":\"\",\"expTime\":\"\","
            + "\"minSz\":\"\",\"lotSz\":\"\",\"tickSz\":\"\"}";
    OkexInstrument instrument = parseJsonInstrument(json);

    ExchangeMetaData metaData =
        OkexAdapters.adaptToExchangeMetaData(List.of(instrument), null);

    assertThat(metaData.getInstruments()).isEmpty();
  }

  private static InstrumentMetaData adaptSingleInstrument(OkexInstrument instrument)
      throws Exception {
    ExchangeMetaData exchangeMetaData =
        OkexAdapters.adaptToExchangeMetaData(List.of(instrument), null);
    assertThat(exchangeMetaData.getInstruments()).hasSize(1);
    return exchangeMetaData.getInstruments().values().iterator().next();
  }

  private static InstrumentMetaData adaptSingleInstrument(
      String instId,
      String instType,
      String state,
      String listTime,
      String expTime,
      String tickSize)
      throws Exception {
    return adaptSingleInstrument(
        parseInstrument(
            instId, instType, state, listTime, expTime, "0.01", "0.01", tickSize, null));
  }

  private static OkexInstrument parseInstrument(
      String instId, String instType, String state, String listTime, String expTime)
      throws Exception {
    return parseInstrument(instId, instType, state, listTime, expTime, "0.01", "0.01", "0.1");
  }

  private static OkexInstrument parseInstrument(
      String instId,
      String instType,
      String state,
      String listTime,
      String expTime,
      String minSize,
      String lotSize,
      String tickSize)
      throws Exception {
    return parseInstrument(
        instId, instType, state, listTime, expTime, minSize, lotSize, tickSize, null);
  }

  private static OkexInstrument parseInstrument(
      String instId,
      String instType,
      String state,
      String listTime,
      String expTime,
      String minSize,
      String lotSize,
      String tickSize,
      String contractValue)
      throws Exception {
    String json =
        String.format(
            "{\"instId\":\"%s\",\"instType\":\"%s\",\"state\":\"%s\",\"listTime\":\"%s\","
                + "\"expTime\":\"%s\",\"minSz\":\"%s\",\"lotSz\":\"%s\",\"tickSz\":\"%s\"%s}",
            instId,
            instType,
            state,
            listTime,
            expTime,
            minSize,
            lotSize,
            tickSize,
            contractValue == null ? "" : ",\"ctVal\":\"" + contractValue + "\"");
    return new ObjectMapper().readValue(json, OkexInstrument.class);
  }

  private static OkexInstrument parseJsonInstrument(String json) throws Exception {
    return new ObjectMapper().readValue(json, OkexInstrument.class);
  }
}
