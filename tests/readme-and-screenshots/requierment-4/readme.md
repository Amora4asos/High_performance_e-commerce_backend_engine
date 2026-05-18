**Requirement 4 - Batch Processing**  
Tested endpoints:  
- POST /api/batch-demo/sales-report  
- POST /api/batch-demo/restock  
- POST /api/batch-demo/cleanup  
- GET /api/batch-demo/jobs  
- GET /api/batch-demo/status  
Result:  
   
 Batch jobs were started through REST endpoints.  
   
 The jobs continued asynchronously in the background.  
   
 The job status was verified using the jobs endpoint.  
   
 The restock batch updated product stock.  
   
 The cleanup job was tested as a simulation.  
Note:  
   
 Cleanup is simulated and does not actually delete old records.  
Evidence:  
   
 screenshots  
