**Requirement 5 - Load Distribution Simulation**  
Tested endpoints:  
- GET /api/resource-demo/load-balancer/nodes  
- GET /api/resource-demo/load-balancer/distribute  
- GET /api/resource-demo/load-balancer/weighted  
Result:  
   
 The system exposed three virtual nodes.  
   
 Round-robin distribution assigned tasks sequentially across nodes.  
   
 Weighted distribution assigned more tasks to higher-weight nodes.  
Note:  
   
 This is a simulation of load distribution.  
   
 It does not forward real HTTP requests to multiple running server instances.  
Evidence:  
   
 screenshots  
