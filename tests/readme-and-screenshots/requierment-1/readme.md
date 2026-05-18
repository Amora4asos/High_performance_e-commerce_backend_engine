**Requirement 1 - Data Integrity & Concurrent Access**  
Tested endpoints:  
- GET /api/demo/stock  
- GET /api/demo/race-condition  
- POST /api/orders  
- POST /api/cart/add  
- POST /api/orders/checkout/{cartId}?usePessimisticLock=true  
Result:  
   
 The stock was checked before and after concurrent access.  
   
 The race-condition test was executed.  
   
 The final stock did not become negative.  
   
 Invalid orders with quantity greater than stock were rejected.  
   
 Checkout was tested with pessimistic locking enabled.  
Evidence:  
   
 screenshots  
