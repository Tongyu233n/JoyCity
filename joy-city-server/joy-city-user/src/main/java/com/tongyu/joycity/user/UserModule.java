package com.tongyu.joycity.user;

import com.tongyu.joycity.framework.BusinessModule;
import org.springframework.context.annotation.Configuration;

/** 账号、权限、积分、会员与签到。 */
@Configuration(proxyBeanMethods = false)
public class UserModule implements BusinessModule {}