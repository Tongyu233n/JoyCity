package com.tongyu.joycity.framework;

import java.lang.annotation.*;
import com.tongyu.joycity.framework.Sessions.Scope;

/** Without an annotation, a controller needs a customer session. */
@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface Access {
    Scope[] value();
}
