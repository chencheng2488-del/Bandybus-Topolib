package com.bandybus.topolib.api;

import java.util.List;

/**
 * 多资源容器适配器：一个容器里可以有多种 {@link ResourceStack}。
 *
 * <p>与 {@link ResourceStorage} 的关系：{@code ResourceStorage} 是“单资源视图”，
 * 本接口是“完整容器视图”。旧实现可以继续只提供 ResourceStorage；需要混合物品/流体
 * 的适配器实现本接口。</p>
 *
 * <p>模拟契约与 ResourceStorage 相同：{@code simulate=true} 返回 N，
 * 在同一 tick 内没有其他修改时，紧接着的 {@code false} 调用必须能成功处理 N。</p>
 *
 * <p>所有方法只在服务端主线程调用。</p>
 */
public interface StackStorage {

    /** 当前容器内容快照；调用方不得修改返回列表。 */
    List<ResourceStack> contents();

    /** 尝试插入，返回实际接收量。variant 必须能由适配器还原为具体资源。 */
    long insert(ResourceStack stack, boolean simulate);

    /**
     * 尝试抽取指定 key/variant，返回实际抽出的栈；抽不到时返回数量为 0 的栈。
     */
    ResourceStack extract(ResourceKey key, String variant, long maxAmount, boolean simulate);

    boolean valid();

    /** 给界面显示的名字。 */
    LocalizedText label();
}
