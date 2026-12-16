package com.example.border.platform.runtime.graph;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.model.WorkspaceId;
import com.example.border.platform.runtime.instance.ObjectInstance;
import com.example.border.platform.runtime.instance.ObjectInstanceStore;
import com.example.border.platform.runtime.instance.RelationshipInstance;
import com.example.border.platform.runtime.instance.RelationshipInstanceStore;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Graph Query：关系遍历。
 *
 * <p>验收点：Customer → Order → OrderItem → Product → Inventory 子图查询正确；
 * 超深度请求被拒绝并说明上限。
 */
class GraphQueryTest {

  private static final WorkspaceId WORKSPACE = WorkspaceId.of("ws-a");

  private ObjectInstanceStore objects;
  private RelationshipInstanceStore relationships;
  private GraphQueryService service;

  @BeforeEach
  void setUp() {
    objects = new ObjectInstanceStore();
    relationships = new RelationshipInstanceStore(objects);
    service = new GraphQueryService(objects, relationships);

    save("c-1", "Customer", Map.of("name", "张三"));
    save("o-1", "Order", Map.of("amount", 100));
    save("i-1", "OrderItem", Map.of("qty", 2));
    save("p-1", "Product", Map.of("name", "Widget"));
    save("s-1", "Inventory", Map.of("qty", 50));

    link("r-1", "placed", "c-1", "Customer", "o-1", "Order");
    link("r-2", "contains", "o-1", "Order", "i-1", "OrderItem");
    link("r-3", "references", "i-1", "OrderItem", "p-1", "Product");
    link("r-4", "stocked", "p-1", "Product", "s-1", "Inventory");
  }

  private void save(String id, String type, Map<String, Object> properties) {
    objects.save(WORKSPACE, new ObjectInstance(id, type, properties, 1));
  }

  private void link(String id, String type, String from, String fromType, String to, String toType) {
    relationships.save(WORKSPACE,
        new RelationshipInstance(id, type, from, fromType, to, toType));
  }

  @Test
  @DisplayName("一跳：从客户找到订单")
  void oneHop() {
    GraphResult result = service.traverse(WORKSPACE,
        new GraphRequest("c-1", 1, GraphDirection.OUTGOING));

    assertThat(result.nodes()).extracting(GraphNode::id).containsExactly("o-1");
    assertThat(result.edges()).extracting(GraphEdge::relationshipType).containsExactly("placed");
  }

  @Test
  @DisplayName("多跳：四跳到达库存")
  void multiHop() {
    GraphResult result = service.traverse(WORKSPACE,
        new GraphRequest("c-1", 4, GraphDirection.OUTGOING));

    assertThat(result.nodes()).extracting(GraphNode::id)
        .containsExactly("o-1", "i-1", "p-1", "s-1");
    assertThat(result.edges()).hasSize(4);
  }

  @Test
  @DisplayName("深度限制：三跳到不了第四跳的库存")
  void depthLimit() {
    GraphResult result = service.traverse(WORKSPACE,
        new GraphRequest("c-1", 3, GraphDirection.OUTGOING));

    assertThat(result.nodes()).extracting(GraphNode::id).containsExactly("o-1", "i-1", "p-1");
    assertThat(result.nodes()).extracting(GraphNode::id).doesNotContain("s-1");
  }

  @Test
  @DisplayName("反向遍历：从产品找到引用它的订单项")
  void reverseTraversal() {
    GraphResult result = service.traverse(WORKSPACE,
        new GraphRequest("p-1", 2, GraphDirection.INCOMING));

    assertThat(result.nodes()).extracting(GraphNode::id).containsExactly("i-1", "o-1");
  }

  @Test
  @DisplayName("双向遍历")
  void bothDirections() {
    GraphResult result = service.traverse(WORKSPACE,
        new GraphRequest("i-1", 1, GraphDirection.BOTH));

    assertThat(result.nodes()).extracting(GraphNode::id)
        .containsExactlyInAnyOrder("o-1", "p-1");
  }

  @Test
  @DisplayName("子图：按关系类型过滤，只保留指定路径")
  void subgraphWithRelationshipFilter() {
    GraphResult result = service.traverse(WORKSPACE,
        new GraphRequest("c-1", 4, GraphDirection.OUTGOING,
            List.of("placed", "contains")));

    assertThat(result.nodes()).extracting(GraphNode::id).containsExactly("o-1", "i-1");
    assertThat(result.edges()).hasSize(2);
  }

  @Test
  @DisplayName("路径查询：返回起点到终点的完整路径")
  void pathQuery() {
    GraphPath path = service.path(WORKSPACE, "c-1", "s-1", 6);

    assertThat(path).isNotNull();
    assertThat(path.nodeIds()).containsExactly("c-1", "o-1", "i-1", "p-1", "s-1");
    assertThat(path.relationshipTypes())
        .containsExactly("placed", "contains", "references", "stocked");
  }

  @Test
  @DisplayName("不可达时路径为空而不是抛异常")
  void unreachablePath() {
    save("orphan", "Customer", Map.of());

    assertThat(service.path(WORKSPACE, "c-1", "orphan", 6)).isNull();
  }

  @Test
  @DisplayName("超深度请求被拒绝并说明上限")
  void excessiveDepthIsRejected() {
    assertThatThrownBy(() -> service.traverse(WORKSPACE,
        new GraphRequest("c-1", GraphQueryService.MAX_DEPTH + 1, GraphDirection.OUTGOING)))
        .isInstanceOf(GraphQueryException.class)
        .hasMessageContaining(String.valueOf(GraphQueryService.MAX_DEPTH));
  }

  @Test
  @DisplayName("节点数量上限防止一次查询拖垮系统")
  void nodeLimitEnforced() {
    GraphResult result = service.traverse(WORKSPACE,
        new GraphRequest("c-1", 4, GraphDirection.OUTGOING, List.of(), 2));

    assertThat(result.nodes()).hasSize(2);
    assertThat(result.truncated()).isTrue();
  }

  @Test
  @DisplayName("起点不存在时报错")
  void unknownStartNodeIsRejected() {
    assertThatThrownBy(() -> service.traverse(WORKSPACE,
        new GraphRequest("not-exist", 1, GraphDirection.OUTGOING)))
        .isInstanceOf(GraphQueryException.class)
        .hasMessageContaining("not-exist");
  }

  @Test
  @DisplayName("Workspace 隔离：别的 Workspace 看不到节点")
  void workspaceIsolation() {
    assertThatThrownBy(() -> service.traverse(WorkspaceId.of("ws-b"),
        new GraphRequest("c-1", 1, GraphDirection.OUTGOING)))
        .isInstanceOf(GraphQueryException.class);
  }
}
