package com.example.border.platform.app.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.action.ApprovalWorkflow;
import com.example.border.platform.action.InMemoryActionAudit;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 客户 VIP 域包加载、资格判定与 ChangeLevel 回读测试。 */
class CustomerVipOntologyTest {

  @TempDir
  Path tempDir;

  @Test
  @DisplayName("customer-vip 域包严格加载，包含四类对象、ChangeLevel 与资格函数")
  void loadsCustomerVipPackStrictly() {
    var ontology = new com.example.border.ontology.loader.OntologyLoader()
        .load(Path.of("src/main/resources/ontology/customer-vip"));
    assertThat(ontology.objectTypes()).containsKeys("cv_customer", "cv_order", "cv_contract", "cv_product");
    assertThat(ontology.actionTypes()).containsKey("ChangeLevel");
    assertThat(ontology.functions()).containsKey("assessVipEligibility");
  }

  @Test
  @DisplayName("资格函数根据金额、等级、违约与战略客户标志输出四分支判定")
  void evaluatesVipEligibility() {
    assertThat(VipEligibilityFunction.assess(Map.of(
        "level", "SILVER", "annual_order_amount", new BigDecimal("120000.00"))))
        .containsEntry("eligible", true).containsEntry("approvalRequired", false);
    assertThat(VipEligibilityFunction.assess(Map.of(
        "level", "STANDARD", "annual_order_amount", new BigDecimal("90000.00"))))
        .containsEntry("eligible", false);
    assertThat(VipEligibilityFunction.assess(Map.of(
        "level", "GOLD", "annual_order_amount", new BigDecimal("600000.00"))))
        .containsEntry("eligible", true).containsEntry("approvalRequired", true);
    assertThat(VipEligibilityFunction.assess(Map.of(
        "level", "SILVER", "annual_order_amount", new BigDecimal("200000.00"),
        "major_breach_open", true)))
        .containsEntry("eligible", false);
  }

  @Test
  @DisplayName("ChangeLevel 幂等执行并同步 CRM 桩供回读，审批未授予时暂停")
  void executesChangeLevelWithIdempotencyAndCrmReadback() {
    String url = "jdbc:h2:file:" + tempDir.resolve("customer-vip-db") + ";DB_CLOSE_DELAY=0";
    try (ProductionOntologyStore store = new ProductionOntologyStore(url, "sa", "")) {
      CrmSyncStub stub = new CrmSyncStub();
      CustomerVipProductionService service = new CustomerVipProductionService(
          store, "default", new ApprovalWorkflow(), new InMemoryActionAudit(), stub);
      service.seedCustomer("default", "C001", Map.of(
          "level", "SILVER", "annual_order_amount", new BigDecimal("120000.00")));
      ActionRequest request = new ActionRequest("ChangeLevel", "idem-c001",
          Map.of("customer_code", "C001", "target_level", "VIP"));
      assertThat(service.executeChangeLevel("default", request))
          .containsEntry("status", "SUCCEEDED").containsEntry("crmSyncedLevel", "VIP");
      assertThat(service.executeChangeLevel("default", request))
          .containsEntry("status", "DUPLICATE");
      assertThat(stub.readLevel("C001")).isEqualTo("VIP");
      assertThat(stub.stateKey("C001")).isEqualTo("customer:C001:crm_synced_level");
      ActionRequest approvalRequest = new ActionRequest("ChangeLevel", "idem-c002",
          Map.of("customer_code", "C002", "target_level", "VIP", "approval_required", true));
      assertThat(service.executeChangeLevel("default", approvalRequest))
          .containsEntry("status", "WAITING_APPROVAL");
      assertThat(stub.readLevel("C002")).isNull();
    }
  }
}
