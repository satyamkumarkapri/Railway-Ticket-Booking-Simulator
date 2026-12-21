package com.railway.allocator;

import com.railway.contract.SeatAllocatorContractTest;

class SequentialSeatAllocatorTest extends SeatAllocatorContractTest {

    @Override
    protected SeatAllocator createAllocator() {
        return new SequentialSeatAllocator();
    }
}
