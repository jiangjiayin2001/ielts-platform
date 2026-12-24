/**
 * swagger-ui-dist 没有自带类型声明。这里只声明"能被 import"，真正的
 * 形状在使用处用局部接口收窄，避免为一个第三方包扩散全局类型。
 */
declare module 'swagger-ui-dist' {
  const dist: unknown
  export default dist
}

declare module 'swagger-ui-dist/swagger-ui.css'
