package io.github.Mehrdadmoradli.c4jnext.agent;

import io.github.Mehrdadmoradli.c4jnext.runtime.ContractRuntime;
import net.bytebuddy.asm.Advice;

final class ConstructorAdvice {
    private ConstructorAdvice() {}

    @Advice.OnMethodExit
    static void exit(@Advice.This Object receiver, @Advice.Origin Class<?> declaringType) {
        ContractRuntime.checkConstructed(receiver, declaringType);
    }
}
