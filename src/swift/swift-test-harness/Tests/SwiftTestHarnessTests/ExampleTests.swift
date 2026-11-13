#if canImport(Testing)
import Testing
import Jiff

@Suite("Jiff Swift Export Tests")
struct JiffExportTests {
    @Test("Jiff swift module imported cleanly")
    func testSwiftModuleLoads() throws {
        #expect(Bool(true), "Jiff swift module imported cleanly")
    }
}
#elseif canImport(XCTest)
import XCTest
import Jiff

final class JiffExportTests: XCTestCase {
    func testSwiftModuleLoads() throws {
        XCTAssertTrue(true, "Jiff swift module imported cleanly")
    }
}
#endif
