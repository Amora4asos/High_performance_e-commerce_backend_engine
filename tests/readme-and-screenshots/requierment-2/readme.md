**Requirement 2 - Resource Management & Capacity Control**  
Tested endpoints:  
- GET /api/resource-demo/status  
- GET /api/resource-demo/rate-limit-test  
- GET /actuator/health  
- GET /actuator/metrics  
Result:  
   
 The system exposes resource monitoring information.  
   
 The health endpoint returned UP.  
   
 The rate-limit endpoint accepted the first requests and rejected additional requests after the configured limit.  
   
 Application logs showed resource monitoring and AOP performance logs.  
Note:  
   
 The rejected rate-limit response may appear as HTTP 500 instead of HTTP 429 because the current implementation throws RuntimeException without a global exception handler.  
Evidence:  
   
 screenshots  
