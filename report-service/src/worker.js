export default {
  async fetch() {
    return new Response(null, { status: 501 });
  },
  async scheduled() {},
};
