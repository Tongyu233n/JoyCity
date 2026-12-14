package com.tongyu.joycity.message;

import com.tongyu.joycity.framework.BusinessModule;
import org.springframework.context.annotation.Configuration;

/** 订阅、通知及 Redis Stream 事件投递。 */
@Configuration(proxyBeanMethods = false)
public class MessageModule implements BusinessModule {}