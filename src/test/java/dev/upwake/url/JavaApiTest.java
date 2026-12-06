package dev.upwake.url;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.upwake.url.data.SpecialUseDomains;
import dev.upwake.url.data.Tlds;
import dev.upwake.url.host.DomainValidator;
import dev.upwake.url.host.Host;
import dev.upwake.url.host.IpPolicy;
import dev.upwake.url.host.PortRange;
import dev.upwake.url.idna.IdnaOptions;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

final class JavaApiTest {
  @Test
  void builderChainsFromJava() {
    UrlPolicy policy = UrlPolicy.builder(Preset.INTERNAL)
        .schemes("https")
        .domain(domain -> domain.tlds(Tlds.iana().plus("srv")))
        .ip(IpPolicy.globalOnly().allow("10.0.0.0/8"))
        .ports(PortRange.of(443), PortRange.of(8443))
        .build();

    assertThat(new UrlValidator(policy).isValid("https://gs-1.mercury.sj.srv:8443/")).isTrue();
    assertThat(new UrlValidator(policy).isValid("https://10.1.2.3/")).isTrue();
  }

  @Test
  void resultIsUsableWithPatternMatching() {
    ValidationResult<Url> result = UrlValidator.of(Preset.WEB).validate("https://example.com/path");

    if (result instanceof ValidationResult.Valid<Url> valid) {
      assertThat(valid.getValue().getHost()).isInstanceOf(Host.Domain.class);
    } else {
      throw new AssertionError("Expected a valid result: " + result);
    }
  }

  @Test
  void violationsAreReadableFromJava() {
    List<Violation> violations = UrlValidator.getDefault().validate("ftp://localhost/").getViolations();

    assertThat(violations).extracting(v -> v.getCode().getId()).contains("scheme.not_allowed", "domain.special_use");
    assertThat(violations.get(0).getCode()).isEqualTo(StandardCode.SCHEME_NOT_ALLOWED);
  }

  @Test
  void customRuleFromJava() {
    UrlRule httpsOnly = url -> url.getScheme().equals("https")
        ? List.of()
        : List.of(new Violation(Component.SCHEME, new CustomCode("scheme.https_only"), "HTTPS only", java.util.Map.of(), java.util.Objects.requireNonNull(url.span(Component.SCHEME))));
    UrlValidator validator = new UrlValidator(UrlPolicy.builder(Preset.WEB).rule(httpsOnly).build());

    assertThat(validator.validate("http://example.com/").getViolations()).extracting(Violation::getCode).containsExactly(new CustomCode("scheme.https_only"));
  }

  @Test
  void invalidBuilderSettingNamesTheSetting() {
    assertThatThrownBy(() -> UrlPolicy.builder(Preset.WEB).maxLength(0).build())
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("maxLength=0");
  }

  @Test
  void domainValidatorFromJava() {
    assertThat(DomainValidator.of(Preset.WEB).validate("bücher.de").orThrow().getAscii()).isEqualTo("xn--bcher-kva.de");
  }

  @Test
  void sharedCollectionsCannotBeChangedFromJava() {
    UrlPolicy policy = UrlValidator.getDefault().getPolicy();
    List<ThrowingCallable> changes = List.of(
        () -> policy.getDomain().getSpecialUse().put("localhost", Allowance.ALLOWED),
        () -> policy.getHostTypes().add(HostType.IP_FUTURE),
        () -> policy.getAuthorityRules().put("http", AuthorityRule.FORBIDDEN),
        () -> policy.getPortRanges().clear(),
        () -> policy.getSchemes().getAllowed().clear(),
        () -> policy.getIp().getForbiddenCategories().clear(),
        () -> Tlds.iana().toSet().clear(),
        () -> SpecialUseDomains.embedded().names().clear(),
        () -> IdnaOptions.DEFAULT.getFlags().clear(),
        () -> StandardCode.all().clear());

    changes.forEach(change -> assertThatThrownBy(change).isInstanceOf(UnsupportedOperationException.class));
  }
}
